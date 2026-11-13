package ps.lylb.ai.knowledge.biz;

import lombok.extern.slf4j.Slf4j;
import com.alibaba.fastjson.JSON;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.biz.chunk.ChunkSplitter;
import ps.lylb.ai.knowledge.biz.chunk.KnowledgeQualityGate;
import ps.lylb.ai.knowledge.biz.chunk.KoMetadataParser;
import ps.lylb.ai.knowledge.integration.es.EsKnowledgePublisher;
import ps.lylb.ai.knowledge.integration.milvus.MilvusKnowledgePublisher;
import ps.lylb.ai.knowledge.model.dto.ChunkDraft;
import ps.lylb.ai.knowledge.model.dto.ChunkMappingDTO;
import ps.lylb.ai.knowledge.model.dto.DocumentMappingDTO;
import ps.lylb.ai.knowledge.model.dto.KoMetadata;
import ps.lylb.ai.knowledge.service.KnowledgeAuditService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import ps.lylb.ai.knowledge.integration.DifyKnowledgeClient;
import ps.lylb.ai.knowledge.integration.config.DifyApiConfig;
import ps.lylb.ai.knowledge.integration.dify.DifyDatasetResponse;
import ps.lylb.ai.knowledge.model.dto.SyncResult;
import ps.lylb.ai.knowledge.model.enums.IndexingTechnique;
import ps.lylb.ai.knowledge.model.enums.RetrievalMethod;
import ps.lylb.ai.knowledge.model.vo.KnowledgeConfigVO;
import ps.lylb.ai.knowledge.model.vo.SyncRecordVO;
import ps.lylb.ai.knowledge.service.KnowledgeConfigService;
import ps.lylb.ai.knowledge.service.KnowledgeSyncService;
import ps.lylb.ai.knowledge.service.SyncRecordService;
import ps.lylb.ai.knowledge.util.BusinessException;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 知识库同步核心编排
 */
@Slf4j
@Service
public class KnowledgeSyncBiz {

    private static final String LOCK_KEY_PREFIX = "ai:knowledge:sync:lock:";
    private static final long LOCK_TTL_MINUTES = 30;

    /** 同步模式常量 */
    private static final String SYNC_MODE_PER_RECORD = "PER_RECORD";
    private static final String SYNC_MODE_AGGREGATED = "AGGREGATED";

    /** 聚合文档记录间分隔符（也是 Dify chunk 的切割点） */
    private static final String GROUP_RECORD_SEPARATOR = "\n###";

    /** 单条 SQL 查询超时（秒） */
    private static final int SQL_TIMEOUT_SECONDS = 300;

    /** 单个知识库同步超时（毫秒）：20 分钟 */
    private static final long PER_DATASET_TIMEOUT_MS = 20 * 60 * 1000L;

    @Resource
    private KnowledgeConfigService knowledgeConfigService;

    @Resource
    private KnowledgeSyncService knowledgeSyncService;

    @Resource
    private SyncRecordService syncRecordService;

    @Resource
    private DifyKnowledgeClient difyKnowledgeClient;

    @Resource
    private DifyApiConfig difyApiConfig;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private DataSource dataSource;

    @Resource
    private ChunkSplitter chunkSplitter;

    @Resource
    private KoMetadataParser koMetadataParser;

    @Resource
    private KnowledgeQualityGate qualityGate;

    @Resource
    private KnowledgeAuditService knowledgeAuditService;

    /** Milvus 发布器（milvus.enabled=true 时装配；Optional 注入，未启用时双写跳过） */
    @Resource
    private ObjectProvider<MilvusKnowledgePublisher> milvusPublisherProvider;

    /** ES 发布器（es.enabled=true 时装配） */
    @Resource
    private ObjectProvider<EsKnowledgePublisher> esPublisherProvider;



    /**
     * 执行全量同步
     */
    public void executeFullSync() {
        List<KnowledgeConfigVO> configs = knowledgeConfigService.listEnabled();
        if (configs.isEmpty()) {
            log.info("没有启用的同步配置，跳过");
            return;
        }

        // 按 datasetName 分组
        Map<String, List<KnowledgeConfigVO>> grouped = configs.stream()
                .collect(Collectors.groupingBy(KnowledgeConfigVO::getDatasetName));

        for (Map.Entry<String, List<KnowledgeConfigVO>> entry : grouped.entrySet()) {
            if (Thread.currentThread().isInterrupted()) {
                log.warn("同步任务收到停止信号，剩余知识库跳过");
                return;
            }
            String datasetName = entry.getKey();
            List<KnowledgeConfigVO> datasetConfigs = entry.getValue();
            try {
                syncOneDataset(datasetName, datasetConfigs);
            } catch (Exception e) {
                log.error("同步知识库失败: datasetName={}", datasetName, e);
            }
        }
    }

    /**
     * 按知识库ID一键清理：清空 Dify 文档 + 删除文档映射 + 删除同步记录(含失败明细)。
     * 各步独立、best-effort（Dify 清理失败不阻断 DB 清理），返回各步删除数量。
     */
    public Map<String, Object> resetDataset(String datasetId) {
        log.info("开始清理知识库: datasetId={}", datasetId);
        int difyDeleted = 0;
        try {
            difyDeleted = difyKnowledgeClient.clearDocuments(datasetId);
        } catch (Exception e) {
            log.warn("清理Dify文档失败，继续清理数据库: datasetId={} err={}", datasetId, e.getMessage());
        }
        int mappingDeleted = knowledgeSyncService.deleteMappingsByDatasetId(datasetId);
        int recordDeleted = syncRecordService.deleteByDatasetId(datasetId);
        log.info("知识库清理完成: datasetId={} dify={} mapping={} record={}",
                datasetId, difyDeleted, mappingDeleted, recordDeleted);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("difyDeleted", difyDeleted);
        result.put("mappingDeleted", mappingDeleted);
        result.put("recordDeleted", recordDeleted);
        return result;
    }

    /**
     * 同步单个知识库（一个datasetName可能对应多个配置）
     */
    private void syncOneDataset(String datasetName, List<KnowledgeConfigVO> configs) {
        // v2：知识唯一存储为 Milvus，不再创建/依赖 Dify Dataset；datasetId 仅作分组与审计标识
        KnowledgeConfigVO firstConfig = configs.get(0);
        String datasetId = firstConfig.getDatasetId() == null ? datasetName : firstConfig.getDatasetId();

        // 分布式锁检查
        String lockKey = LOCK_KEY_PREFIX + datasetId;
        Boolean locked = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, "1", LOCK_TTL_MINUTES, TimeUnit.MINUTES);
        if (locked == null || !locked) {
            log.warn("知识库正在同步中，跳过: datasetId={}", datasetId);
            return;
        }

        // 检查RUNNING记录：此处已持有锁，若仍存在 RUNNING 记录，必为上次进程崩溃的残留（真正在跑的同步会持有锁，拿不到锁）→ 标记失败并接管，避免永久卡死
        SyncRecordVO runningRecord = syncRecordService.getRunningByDatasetId(datasetId);
        if (runningRecord != null) {
            log.warn("发现崩溃残留的RUNNING记录，标记失败并接管: recordId={}", runningRecord.getId());
            syncRecordService.updateFailed(runningRecord.getId(), "进程崩溃残留，已自动接管清理", 0, 0, 0);
        }

        Long recordId = null;
        long startTime = System.currentTimeMillis();
        long deadline = startTime + PER_DATASET_TIMEOUT_MS;
        try {
            recordId = syncRecordService.createRecord(datasetId, datasetName);

            // 阶段1: 逐配置 JDBC 流式读取 → 模板拼装 → MD5 增量检测 → Dify 推送
            //         同时收集每个配置的活跃 sourceId，复用于阶段2孤儿检测
            SyncResult totalResult = new SyncResult();
            Map<Long, List<String>> configActiveSourceIds = new LinkedHashMap<>();

            List<MilvusKnowledgePublisher.SourceDoc> milvusDocs = new ArrayList<>();
            for (KnowledgeConfigVO config : configs) {
                if (System.currentTimeMillis() > deadline) {
                    throw new BusinessException("同步超时（超过 " + (PER_DATASET_TIMEOUT_MS / 60000) + " 分钟），终止: datasetName=" + datasetName);
                }
                SyncResult result = syncOneConfig(recordId, config, milvusDocs);
                totalResult.merge(result);
                configActiveSourceIds.put(config.getId(), result.getActiveSourceIds());

                // 质量门禁：行数环比波动（完成后判定；触发则审计告警且不回写基准，供下次继续对比）
                KnowledgeQualityGate.GateResult rowGate = qualityGate.checkRowCount(
                        config.getId(), config.getLastRowCount(), result.getTotalCount());
                if (!rowGate.isPassed()) {
                    knowledgeAuditService.record("SYNC_BATCH", "system", "CONFIG", String.valueOf(config.getId()),
                            null, "{\"totalCount\":" + result.getTotalCount() + "}",
                            String.valueOf(recordId), "[GATE_BREACH] " + rowGate.getReason());
                } else {
                    knowledgeConfigService.updateLastRowCount(config.getId(), result.getTotalCount());
                }
            }

            // Milvus 双写（publish_milvus=1 的配置在同步中收集；失败不阻断 Dify 主流程）
            if (!milvusDocs.isEmpty()) {
                MilvusKnowledgePublisher publisher = milvusPublisherProvider.getIfAvailable();
                if (publisher != null) {
                    try {
                        publisher.publishSources(milvusDocs);
                        knowledgeAuditService.record("SYNC_BATCH", "system", "DATASET", datasetId,
                                null, "{\"milvusPublished\":" + milvusDocs.size() + "}",
                                String.valueOf(recordId), "知识发布(Milvus)");
                    } catch (Exception e) {
                        log.error("Milvus发布失败(不阻断主流程): datasetName={}, {}", datasetName, e.getMessage());
                        knowledgeAuditService.record("SYNC_BATCH", "system", "DATASET", datasetId,
                                null, null, String.valueOf(recordId), "Milvus发布失败: " + e.getMessage());
                    }
                }
                EsKnowledgePublisher esPublisher = esPublisherProvider.getIfAvailable();
                if (esPublisher != null) {
                    List<EsKnowledgePublisher.SourceDoc> esDocs = milvusDocs.stream()
                            .map(d -> EsKnowledgePublisher.SourceDoc.builder()
                                    .sourceId(d.getSourceId()).sourceType(d.getSourceType())
                                    .storeScope(d.getStoreScope()).status(d.getStatus())
                                    .brandId(d.getBrandId()).categoryPath(d.getCategoryPath())
                                    .chunkTexts(d.getChunkTexts()).build())
                                    .collect(Collectors.toList());
                    try {
                        esPublisher.publishSources(esDocs);
                        knowledgeAuditService.record("SYNC_BATCH", "system", "DATASET", datasetId,
                                null, "{\"esPublished\":" + esDocs.size() + "}",
                                String.valueOf(recordId), "知识发布(ES)");
                    } catch (Exception e) {
                        log.error("ES发布失败(不阻断主流程): datasetName={}, {}", datasetName, e.getMessage());
                        knowledgeAuditService.record("SYNC_BATCH", "system", "DATASET", datasetId,
                                null, null, String.valueOf(recordId), "ES发布失败: " + e.getMessage());
                    }
                }
            }

            // 阶段2: 删除孤儿文档（复用阶段1收集的 sourceId，避免重复查询）+ 联动清理 Milvus 行
            List<MilvusKnowledgePublisher.SourceDoc> milvusOrphans = new ArrayList<>();
            for (KnowledgeConfigVO config : configs) {
                List<String> activeSourceIds = configActiveSourceIds.getOrDefault(config.getId(), Collections.emptyList());
                if (activeSourceIds.isEmpty()) {
                    log.info("源数据为空，跳过孤儿检测: configId={}", config.getId());
                    continue;
                }
                try {
                    List<DocumentMappingDTO> orphans =
                            knowledgeSyncService.detectAndDeleteOrphans(config.getId(), config.getDatasetId(), activeSourceIds);
                    totalResult.setDeleteCount(totalResult.getDeleteCount() + orphans.size());
                    for (DocumentMappingDTO orphan : orphans) {
                        milvusOrphans.add(MilvusKnowledgePublisher.SourceDoc.builder()
                                .sourceId(orphan.getSourceId())
                                .sourceType(routeMilvusSourceType(null, orphan.getSourceId()))
                                .chunkTexts(Arrays.asList("(deleted)"))
                                .build());
                    }
                } catch (Exception e) {
                    log.error("孤儿检测失败，跳过: configId={}", config.getId(), e);
                }
            }
            if (!milvusOrphans.isEmpty()) {
                MilvusKnowledgePublisher publisher = milvusPublisherProvider.getIfAvailable();
                EsKnowledgePublisher esPublisher = esPublisherProvider.getIfAvailable();
                for (MilvusKnowledgePublisher.SourceDoc orphan : milvusOrphans) {
                    if (publisher != null) {
                        publisher.deleteSource(orphan.getSourceId(), orphan.getSourceType());
                    }
                    if (esPublisher != null) {
                        esPublisher.deleteSource(orphan.getSourceId(), orphan.getSourceType());
                    }
                }
                knowledgeAuditService.record("SYNC_BATCH", "system", "DATASET", datasetId,
                        null, "{\"orphanDeleted\":" + milvusOrphans.size() + "}",
                        String.valueOf(recordId), "孤儿行联动删除(Milvus+ES)");
            }

            long costMs = System.currentTimeMillis() - startTime;
            syncRecordService.updateSuccessWithChunk(recordId, totalResult.getTotalCount(), totalResult.getInsertCount(),
                    totalResult.getUpdateCount(), totalResult.getSkipCount(), totalResult.getDeleteCount(),
                    totalResult.getFailCount(), totalResult.getChunkInsertCount(), totalResult.getChunkUpdateCount(),
                    totalResult.getChunkDeleteCount(), costMs);
            log.info("同步完成: datasetName={}, total={}, insert={}, update={}, skip={}, delete={}, fail={}, cost={}ms",
                    datasetName, totalResult.getTotalCount(), totalResult.getInsertCount(),
                    totalResult.getUpdateCount(), totalResult.getSkipCount(), totalResult.getDeleteCount(),
                    totalResult.getFailCount(), costMs);

        } catch (Exception e) {
            long costMs = System.currentTimeMillis() - startTime;
            if (recordId != null) {
                syncRecordService.updateFailed(recordId, e.getMessage(), 0, 0, costMs);
            }
            log.error("同步知识库异常: datasetName={}", datasetName, e);
        } finally {
            stringRedisTemplate.delete(lockKey);
        }
    }

    /**
     * 同步单个配置（根据 groupField 自动选择逐条/聚合模式）
     */
    private SyncResult syncOneConfig(Long recordId, KnowledgeConfigVO config,
                                     List<MilvusKnowledgePublisher.SourceDoc> milvusDocs) {
        boolean hasGroupField = config.getGroupField() != null && !config.getGroupField().trim().isEmpty();

        // 获取该配置下已有的映射
        List<DocumentMappingDTO> existingMappings = knowledgeSyncService.listSyncedByConfigId(config.getId(), config.getDatasetId());

        // 模式切换检测
        String expectedMode = hasGroupField ? SYNC_MODE_AGGREGATED : SYNC_MODE_PER_RECORD;
        if (!existingMappings.isEmpty()) {
            String currentMode = existingMappings.get(0).getSyncMode();
            if (currentMode != null && !currentMode.equals(expectedMode)) {
                log.info("检测到同步模式切换: configId={}, {} → {}, 执行全量重建",
                        config.getId(), currentMode, expectedMode);
                cleanupAllMappings(existingMappings);
                existingMappings = Collections.emptyList();
            }
        }

        if (hasGroupField) {
            return syncOneConfigAggregated(recordId, config, existingMappings, milvusDocs);
        }
        return syncOneConfigPerRecord(recordId, config, existingMappings, milvusDocs);
    }

    /**
     * 清理配置下所有映射和 Dify 文档（模式切换时使用）
     */
    private void cleanupAllMappings(List<DocumentMappingDTO> mappings) {
        for (DocumentMappingDTO mapping : mappings) {
            if (mapping.getDifyDocumentId() != null) {
                try {
                    difyKnowledgeClient.deleteDocument(mapping.getDatasetId(), mapping.getDifyDocumentId());
                } catch (Exception e) {
                    log.warn("模式切换-删除旧文档失败: documentId={}", mapping.getDifyDocumentId(), e);
                }
            }
            mapping.setSyncStatus("DELETED");
            knowledgeSyncService.updateMapping(mapping);
        }
    }

    /**
     * 逐条模式同步（流式单次读取）
     * 一次性流式读取 innerSql，每行渲染为一个 Dify 文档；MD5 增量检测。
     * 逐条文档相互独立，无需 ORDER BY（省掉大结果集排序）。
     */
    private SyncResult syncOneConfigPerRecord(Long recordId, KnowledgeConfigVO config,
                                               List<DocumentMappingDTO> existingMappings,
                                               List<MilvusKnowledgePublisher.SourceDoc> milvusDocs) {
        SyncResult result = new SyncResult();
        Map<String, DocumentMappingDTO> mappingMap = existingMappings.stream()
                .collect(Collectors.toMap(DocumentMappingDTO::getSourceId, m -> m, (a, b) -> a));

        String sourceIdField = config.getSourceIdField();
        String innerSql = config.getQuerySql();
        // 流式单次读取：不再分页重算内层 SQL
        String fullSql = "SELECT * FROM (" + innerSql + ") _p";

        List<EnrichRule> enrichRules = parseEnrichRules(config.getEnrichConfig());
        boolean hasEnrich = !enrichRules.isEmpty();
        // chunk 模式：空块行计数（质量门禁）
        int blankRowCount = 0;
        // 本地新库无 Dify datasetId：兜底 datasetName（仅作标识，v2 知识存储为 Milvus/ES）
        String datasetId = StringUtils.hasText(config.getDatasetId())
                ? config.getDatasetId() : config.getDatasetName();

        try (Connection conn = dataSource.getConnection()) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("SET SESSION group_concat_max_len = 65535");
            }
            try (PreparedStatement ps = conn.prepareStatement(fullSql,
                    ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
                ps.setFetchSize(Integer.MIN_VALUE);
                ps.setQueryTimeout(SQL_TIMEOUT_SECONDS);
                try (ResultSet rs = ps.executeQuery()) {
                    Map<String, Map<String, String>> enrichCache = new HashMap<>();
                    while (rs.next()) {
                        if (Thread.currentThread().isInterrupted()) {
                            log.warn("逐条同步被中断: configId={}, 已处理 {} 条", config.getId(), result.getTotalCount());
                            throw new BusinessException("同步任务收到停止信号");
                        }
                        try {
                            Map<String, String> enrichMap = hasEnrich ? enrichFields(enrichRules, rs, enrichCache) : null;
                            String sourceId = rs.getString(sourceIdField);
                            String sourceTitle = config.getSourceTitleField() != null
                                    ? rs.getString(config.getSourceTitleField()) : sourceId;
                            if (sourceTitle == null || sourceTitle.isEmpty()) {
                                sourceTitle = sourceId;
                            }

                            result.addActiveSourceId(sourceId);
                            result.incrementTotal();

                            // ===== v2：信息单元切块（未配置模板=单块），docHash 行级短路 + chunk 级 diff =====
                            List<ChunkDraft> drafts;
                            String metadataJson;
                            if (StringUtils.hasText(config.getChunkTemplatesJson())) {
                                List<ChunkDraft> chunkDrafts = chunkSplitter.split(config.getChunkTemplatesJson(),
                                        config.getContentTemplate(), tpl -> renderTemplate(tpl, rs, enrichMap));
                                KoMetadata koMetadata = koMetadataParser.parse(config.getMetadataTemplateJson(),
                                        tpl -> renderTemplate(tpl, rs, enrichMap));
                                metadataJson = koMetadataParser.toJson(koMetadata);
                                if (chunkDrafts.isEmpty()) {
                                    // 空块：宁缺毋滥，计入空块率门禁
                                    blankRowCount++;
                                    result.incrementBlank();
                                    continue;
                                }
                                drafts = chunkDrafts;
                            } else {
                                // 未配置分块模板：content_template 整体作为单块（存量配置平滑进入 Milvus 路径）
                                String single = renderTemplate(config.getContentTemplate(), rs, enrichMap);
                                if (!StringUtils.hasText(single)) {
                                    blankRowCount++;
                                    result.incrementBlank();
                                    continue;
                                }
                                drafts = new ArrayList<>(Collections.singletonList(
                                        new ChunkDraft(ChunkSplitter.MAIN_CHUNK_KEY, 0, "主体", single)));
                                metadataJson = null;
                            }

                            final String finalMetadataJson = metadataJson;
                            String contentHash = md5(drafts.stream()
                                    .map(d -> d.hashOf(finalMetadataJson))
                                    .collect(Collectors.joining("|")));

                            DocumentMappingDTO existing = mappingMap.get(sourceId);
                            if (existing != null && Objects.equals(existing.getContentHash(), contentHash)) {
                                result.incrementSkip();
                                continue;
                            }

                            // 确保主体映射存在（chunk_mapping.mapping_id 依赖其回填 id）
                            if (existing == null) {
                                DocumentMappingDTO newMapping = new DocumentMappingDTO();
                                newMapping.setDatasetId(datasetId);
                                newMapping.setConfigId(config.getId());
                                newMapping.setSourceId(sourceId);
                                newMapping.setSourceTitle(sourceTitle);
                                newMapping.setContentHash(contentHash);
                                newMapping.setSyncMode(SYNC_MODE_PER_RECORD);
                                existing = knowledgeSyncService.ensureMapping(newMapping);
                                mappingMap.put(sourceId, existing);
                            }

                            // chunk 级 diff（本地映射表对比，无外部调用）：块级增删改收敛为
                            // 「变更主体收集」——Milvus 按主体 upsert，重发布自然覆盖块的增删改
                            Map<String, ChunkMappingDTO> oldChunks =
                                    knowledgeSyncService.listChunksByMappingId(existing.getId()).stream()
                                            .collect(Collectors.toMap(ChunkMappingDTO::getChunkKey, c -> c, (a, b) -> a));
                            int chunkInserted = 0;
                            int chunkUpdated = 0;
                            int chunkDeleted = 0;
                            String contentText = drafts.stream()
                                    .map(ChunkDraft::getText).collect(Collectors.joining("\n"));
                            for (ChunkDraft draft : drafts) {
                                String chunkHash = draft.hashOf(metadataJson);
                                ChunkMappingDTO old = oldChunks.get(draft.getKey());
                                if (old != null && Objects.equals(old.getChunkHash(), chunkHash)) {
                                    continue;
                                }
                                if (old != null) {
                                    old.setChunkHash(chunkHash);
                                    old.setContentText(draft.getText());
                                    old.setChunkTitle(draft.getTitle());
                                    old.setChunkIndex(draft.getIndex());
                                    old.setMetadataJson(metadataJson);
                                    knowledgeSyncService.updateChunk(old);
                                    chunkUpdated++;
                                } else {
                                    knowledgeSyncService.insertChunk(buildChunkMapping(
                                            config, existing, sourceId, draft, chunkHash, metadataJson));
                                    chunkInserted++;
                                }
                            }
                            for (ChunkMappingDTO old : oldChunks.values()) {
                                boolean stillExists = drafts.stream().anyMatch(d -> d.getKey().equals(old.getChunkKey()));
                                if (!stillExists && old.getId() != null) {
                                    knowledgeSyncService.deleteChunkById(old.getId());
                                    chunkDeleted++;
                                }
                            }
                            result.addChunkCounts(chunkInserted, chunkUpdated, chunkDeleted);
                            existing.setContentHash(contentHash);
                            existing.setContentText(contentText);
                            existing.setSyncMode(SYNC_MODE_PER_RECORD);
                            knowledgeSyncService.updateMapping(existing);
                            result.incrementUpdate();

                            // Milvus 发布收集（批次末统一 embedding + upsert）
                            if (config.getPublishMilvus() != null && config.getPublishMilvus() == 1) {
                                KoMetadata koForMilvus = StringUtils.hasText(metadataJson)
                                        ? JSON.parseObject(metadataJson, KoMetadata.class) : null;
                                milvusDocs.add(MilvusKnowledgePublisher.SourceDoc.builder()
                                        .sourceId(sourceId)
                                        .sourceType(routeMilvusSourceType(koForMilvus, sourceId))
                                        .storeScope(koForMilvus == null ? "*" : koForMilvus.getStoreScope())
                                        .status(koForMilvus == null ? "" : koForMilvus.getStatus())
                                        .brandId(koForMilvus == null ? "" : koForMilvus.getBrand())
                                        .categoryPath(koForMilvus == null ? "" : koForMilvus.getCategory())
                                        .chunkTexts(drafts.stream().map(ChunkDraft::getText).collect(Collectors.toList()))
                                        .build());
                            }
                        } catch (BusinessException e) {
                            throw e;
                        } catch (Exception e) {
                            result.incrementFail();
                            log.warn("同步单条数据失败: configId={}", config.getId(), e);
                            try {
                                String sourceId = rs.getString(sourceIdField);
                                String sourceTitle = config.getSourceTitleField() != null
                                        ? rs.getString(config.getSourceTitleField()) : sourceId;
                                if (sourceTitle == null || sourceTitle.isEmpty()) {
                                    sourceTitle = sourceId;
                                }
                                knowledgeSyncService.insertFailDetail(recordId, sourceId, sourceTitle, e.getMessage());
                            } catch (Exception ex) {
                                log.warn("记录失败明细异常", ex);
                            }
                        }
                    }
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("逐条同步-流式读取失败: configId={}", config.getId(), e);
            throw new BusinessException("数据源查询失败: " + e.getMessage());
        }

        // 质量门禁：渲染空块率（完成后判定，审计告警）
        KnowledgeQualityGate.GateResult blankGate = qualityGate.checkBlankRate(
                config.getId(), result.getTotalCount(), blankRowCount);
        if (!blankGate.isPassed()) {
            knowledgeAuditService.record("SYNC_BATCH", "system", "CONFIG", String.valueOf(config.getId()),
                    null, "{\"totalRows\":" + result.getTotalCount() + ",\"blankRows\":" + blankRowCount + "}",
                    null, "[GATE_BREACH] " + blankGate.getReason());
        }

        log.info("逐条同步完成: configId={}, 共 {} 条", config.getId(), result.getTotalCount());
        return result;
    }

    /**
     * 聚合模式同步（流式单次读取）
     * 按 groupField 排序一次性流式读取 → 组键变化时 flush 当前分组 → 按 groupMaxRecords 拆分 → MD5 增量检测。
     * 同组行在排序后连续，组键变化即代表上一组已完整，无需 carry-over。
     */
    private SyncResult syncOneConfigAggregated(Long recordId, KnowledgeConfigVO config,
                                                List<DocumentMappingDTO> existingMappings,
                                                List<MilvusKnowledgePublisher.SourceDoc> milvusDocs) {
        SyncResult result = new SyncResult();
        Map<String, DocumentMappingDTO> mappingMap = existingMappings.stream()
                .collect(Collectors.toMap(DocumentMappingDTO::getSourceId, m -> m, (a, b) -> a));

        int maxRecords = config.getGroupMaxRecords() != null ? config.getGroupMaxRecords() : 100;
        String datasetId = config.getDatasetId();
        String indexingTechnique = config.getIndexingTechnique() != null
                ? config.getIndexingTechnique() : IndexingTechnique.HIGH_QUALITY;

        String groupField = config.getGroupField();
        String innerSql = config.getQuerySql();
        // 流式单次读取：按 groupField 排序保证同组连续，组键变化即 flush
        String fullSql = "SELECT * FROM (" + innerSql + ") _p ORDER BY `" + groupField + "`";

        List<String> activeGroupKeys = new ArrayList<>();
        // 当前正在收集的分组（排序后同组连续，组键变化即完整）
        String currentGroup = null;
        List<String> currentRecords = new ArrayList<>();

        List<EnrichRule> enrichRules = parseEnrichRules(config.getEnrichConfig());
        boolean hasEnrich = !enrichRules.isEmpty();

        try (Connection conn = dataSource.getConnection()) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("SET SESSION group_concat_max_len = 65535");
            }
            try (PreparedStatement ps = conn.prepareStatement(fullSql,
                    ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
                ps.setFetchSize(Integer.MIN_VALUE);
                ps.setQueryTimeout(SQL_TIMEOUT_SECONDS);
                try (ResultSet rs = ps.executeQuery()) {
                    Map<String, Map<String, String>> enrichCache = new HashMap<>();
                    while (rs.next()) {
                        if (Thread.currentThread().isInterrupted()) {
                            log.warn("聚合同步被中断: configId={}, 已处理 {} 组", config.getId(), activeGroupKeys.size());
                            throw new BusinessException("同步任务收到停止信号");
                        }
                        Map<String, String> enrichMap = hasEnrich ? enrichFields(enrichRules, rs, enrichCache) : null;
                        String groupValue = rs.getString(groupField);
                        if (groupValue == null || groupValue.trim().isEmpty()) {
                            groupValue = "(未分组)";
                        }
                        // 组键变化：上一分组已连续完整，flush
                        if (currentGroup != null && !groupValue.equals(currentGroup)) {
                            flushAggregatedGroup(config, recordId, datasetId, indexingTechnique, maxRecords,
                                    mappingMap, currentGroup, currentRecords, activeGroupKeys, result, milvusDocs);
                            currentRecords = new ArrayList<>();
                        }
                        currentRecords.add(renderTemplate(config.getGroupTemplate(), rs, enrichMap));
                        currentGroup = groupValue;
                    }
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("聚合模式-流式读取失败: configId={}", config.getId(), e);
            throw new BusinessException("数据源查询失败: " + e.getMessage());
        }

        // flush 最后一组
        if (currentGroup != null && !currentRecords.isEmpty()) {
            flushAggregatedGroup(config, recordId, datasetId, indexingTechnique, maxRecords,
                    mappingMap, currentGroup, currentRecords, activeGroupKeys, result, milvusDocs);
        }

        log.info("聚合同步完成: configId={}, 共 {} 组", config.getId(), activeGroupKeys.size());
        result.setActiveSourceIds(activeGroupKeys);
        return result;
    }

    /**
     * flush 单个聚合分组：包装成单元素 groupBuffer 交由 processAggregatedGroups 处理（拆分/MD5/推送）
     */
    private void flushAggregatedGroup(KnowledgeConfigVO config, Long recordId,
                                       String datasetId, String indexingTechnique, int maxRecords,
                                       Map<String, DocumentMappingDTO> mappingMap,
                                       String groupValue, List<String> records,
                                       List<String> activeGroupKeys, SyncResult result,
                                       List<MilvusKnowledgePublisher.SourceDoc> milvusDocs) {
        LinkedHashMap<String, List<String>> one = new LinkedHashMap<>();
        one.put(groupValue, records);
        processAggregatedGroups(config, recordId, datasetId, indexingTechnique, maxRecords,
                mappingMap, one, activeGroupKeys, result, milvusDocs);
    }

    /**
     * 处理聚合分组：按 maxRecords 拆分 → MD5 增量检测 → Dify 推送 → 更新映射
     */
    private void processAggregatedGroups(KnowledgeConfigVO config, Long recordId,
                                          String datasetId, String indexingTechnique, int maxRecords,
                                          Map<String, DocumentMappingDTO> mappingMap,
                                          LinkedHashMap<String, List<String>> groupBuffer,
                                          List<String> activeGroupKeys, SyncResult result,
                                       List<MilvusKnowledgePublisher.SourceDoc> milvusDocs) {
        for (Map.Entry<String, List<String>> entry : groupBuffer.entrySet()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new BusinessException("同步任务收到停止信号");
            }
            String groupValue = entry.getKey();
            List<String> records = entry.getValue();

            // 按 maxRecords 拆分
            List<List<String>> subGroups = new ArrayList<>();
            for (int i = 0; i < records.size(); i += maxRecords) {
                subGroups.add(records.subList(i, Math.min(i + maxRecords, records.size())));
            }

            for (int i = 0; i < subGroups.size(); i++) {
                String groupKey = subGroups.size() == 1 ? groupValue : groupValue + "-" + (i + 1);
                activeGroupKeys.add(groupKey);
                result.incrementTotal();

                try {
                        String contentText = String.join(GROUP_RECORD_SEPARATOR, subGroups.get(i));
                        String contentHash = md5(contentText);

                        DocumentMappingDTO existing = mappingMap.get(groupKey);
                        if (existing != null && Objects.equals(existing.getContentHash(), contentHash)) {
                            result.incrementSkip();
                            continue;
                        }

                        // 组键=主体，组文本=单块（聚合知识类主体进 Milvus；chunk_templates 暂不适用聚合模式）
                        if (existing == null) {
                            DocumentMappingDTO mapping = new DocumentMappingDTO();
                            mapping.setDatasetId(datasetId);
                            mapping.setConfigId(config.getId());
                            mapping.setSourceId(groupKey);
                            mapping.setSourceTitle(groupKey);
                            mapping.setContentHash(contentHash);
                            mapping.setSyncMode(SYNC_MODE_AGGREGATED);
                            knowledgeSyncService.upsertMapping(mapping);
                            existing = mapping;
                        }
                        List<ChunkMappingDTO> oldChunks = knowledgeSyncService.listChunksByMappingId(existing.getId());
                        final DocumentMappingDTO finalExisting = existing;
                        ChunkMappingDTO mainChunk = oldChunks.stream()
                                .filter(c -> ChunkSplitter.MAIN_CHUNK_KEY.equals(c.getChunkKey()))
                                .findFirst().orElseGet(() -> {
                                    ChunkMappingDTO c = new ChunkMappingDTO();
                                    c.setMappingId(finalExisting.getId());
                                    c.setConfigId(config.getId());
                                    c.setDatasetId(datasetId);
                                    c.setSourceId(groupKey);
                                    c.setChunkKey(ChunkSplitter.MAIN_CHUNK_KEY);
                                    c.setChunkIndex(0);
                                    c.setChunkTitle(groupKey);
                                    return c;
                                });
                        mainChunk.setChunkHash(contentHash);
                        mainChunk.setContentText(contentText);
                        mainChunk.setMetadataJson(null);
                        if (mainChunk.getId() != null) {
                            knowledgeSyncService.updateChunk(mainChunk);
                            result.incrementChunkUpdate();
                        } else {
                            knowledgeSyncService.insertChunk(mainChunk);
                            result.incrementChunkInsert();
                        }
                        existing.setContentHash(contentHash);
                        existing.setContentText(contentText);
                        existing.setSyncMode(SYNC_MODE_AGGREGATED);
                        knowledgeSyncService.updateMapping(existing);
                        if (config.getPublishMilvus() != null && config.getPublishMilvus() == 1) {
                            milvusDocs.add(MilvusKnowledgePublisher.SourceDoc.builder()
                                    .sourceId(groupKey)
                                    .sourceType(routeMilvusSourceType(null, groupKey))
                                    .storeScope("*")
                                    .status("")
                                    .brandId("")
                                    .categoryPath("")
                                    .chunkTexts(Collections.singletonList(contentText))
                                    .build());
                        }
                        if (mappingMap.containsKey(groupKey)) {
                            result.incrementUpdate();
                        } else {
                            result.incrementInsert();
                        }
                } catch (Exception e) {
                    result.incrementFail();
                    log.warn("聚合模式-同步分组失败: configId={}, groupKey={}", config.getId(), groupKey, e);
                    try {
                        knowledgeSyncService.insertFailDetail(recordId, groupKey, groupKey, e.getMessage());
                    } catch (Exception ex) {
                        log.warn("记录失败明细异常", ex);
                    }
                }
            }
        }
    }

    /**
     * 渲染模板：替换 {column_name} 为 ResultSet 中的值
     */
    private String renderTemplate(String template, ResultSet rs) throws Exception {
        return renderTemplate(template, rs, null);
    }

    /**
     * 渲染模板：替换 {column_name}；优先取富化字段（enrichMap），再回退 ResultSet
     */
    private String renderTemplate(String template, ResultSet rs, Map<String, String> enrichMap) throws Exception {
        if (template == null || template.isEmpty()) {
            return "";
        }
        // 简单模板替换：匹配 {xxx}，先查富化 map，再回退 ResultSet 取值
        StringBuilder result = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            if (template.charAt(i) == '{') {
                int end = template.indexOf('}', i + 1);
                if (end > 0) {
                    String columnName = template.substring(i + 1, end);
                    String value = (enrichMap != null && enrichMap.containsKey(columnName))
                            ? enrichMap.get(columnName) : rs.getString(columnName);
                    result.append(value != null ? value : "");
                    i = end + 1;
                    continue;
                }
            }
            result.append(template.charAt(i));
            i++;
        }
        return result.toString();
    }

    /**
     * enrich_config 富化规则（fastjson 解析）
     */
    private static class EnrichRule {
        public String srcField;
        public String table;
        public String keyCol;
        public String valCol;
        public String alias;
        /** 是否在每行带上原编码（"编码 - 名称"），默认 false 只输出名称 */
        public Boolean includeKey;
    }

    /**
     * 解析 enrich_config JSON 为规则列表；空/异常返回空列表（跳过富化）
     */
    private List<EnrichRule> parseEnrichRules(String enrichConfig) {
        if (enrichConfig == null || enrichConfig.trim().isEmpty()) {
            return Collections.emptyList();
        }
        try {
            List<EnrichRule> rules = JSON.parseArray(enrichConfig, EnrichRule.class);
            return rules != null ? rules : Collections.emptyList();
        } catch (Exception e) {
            log.warn("enrich_config 解析失败，跳过富化: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 对当前行按规则富化：拆 srcField 编码 → 批量查名称 → 拼成换行分隔的别名值
     *
     * @return alias -> 换行分隔的名称串（找不到名称的回退原编码）
     */
    private Map<String, String> enrichFields(List<EnrichRule> rules, ResultSet rs,
                                              Map<String, Map<String, String>> cache) throws Exception {
        Map<String, String> out = new HashMap<>();
        if (rules == null || rules.isEmpty()) {
            return out;
        }
        // 每次富化从池里借一个健康连接、用完即还：避免长同步中连接被 MySQL wait_timeout 关闭（"Connection is closed"）导致后续行全部失败
        try (Connection enrichConn = dataSource.getConnection()) {
        for (EnrichRule rule : rules) {
            String raw = rs.getString(rule.srcField);
            if (raw == null || raw.trim().isEmpty()) {
                out.put(rule.alias, "");
                continue;
            }
            // 拆码（逗号分隔），去空去重保序
            LinkedHashSet<String> codes = new LinkedHashSet<>();
            for (String p : raw.split(",")) {
                String c = p.trim();
                if (!c.isEmpty()) {
                    codes.add(c);
                }
            }
            if (codes.isEmpty()) {
                out.put(rule.alias, "");
                continue;
            }
            String cacheKey = rule.table + "|" + rule.keyCol + "|" + rule.valCol;
            Map<String, String> nameMap = cache.computeIfAbsent(cacheKey, k -> new HashMap<>());
            // 找未缓存的编码，批量查（跨行缓存，避免重复查同名商品/门店）
            List<String> missing = new ArrayList<>();
            for (String c : codes) {
                if (!nameMap.containsKey(c)) {
                    missing.add(c);
                }
            }
            if (!missing.isEmpty()) {
                loadEnrichNames(enrichConn, rule, missing, nameMap);
            }
            // 拼成换行分隔；includeKey=true 时每行带原编码（"编码 - 名称"），找不到名称的回退原编码
            boolean includeKey = Boolean.TRUE.equals(rule.includeKey);
            StringBuilder sb = new StringBuilder();
            for (String c : codes) {
                String name = nameMap.get(c);
                String display = name != null ? name : c;
                sb.append(includeKey ? c + " - " + display : display).append("\n");
            }
            out.put(rule.alias, sb.length() > 0 ? sb.substring(0, sb.length() - 1) : "");
        }
        } // end try (enrichConn 借还)
        return out;
    }

    /**
     * 批量按 keyCol IN (...) 查名称，写入 nameMap；分批避免超大 IN 列表
     */
    private void loadEnrichNames(Connection conn, EnrichRule rule, List<String> codes,
                                  Map<String, String> nameMap) throws Exception {
        int batchSize = 500;
        for (int start = 0; start < codes.size(); start += batchSize) {
            int end = Math.min(start + batchSize, codes.size());
            List<String> batch = codes.subList(start, end);
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT `").append(rule.keyCol).append("`, `").append(rule.valCol)
                    .append("` FROM `").append(rule.table)
                    .append("` WHERE `").append(rule.keyCol).append("` IN (");
            for (int i = 0; i < batch.size(); i++) {
                if (i > 0) {
                    sql.append(",");
                }
                sql.append("?");
            }
            sql.append(")");
            try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                for (int i = 0; i < batch.size(); i++) {
                    ps.setString(i + 1, batch.get(i));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String k = rs.getString(1);
                        String v = rs.getString(2);
                        nameMap.put(k, v != null ? v : "");
                    }
                }
            }
        }
    }

    /**
     * 构建块映射（Biz 侧组装，映射 id 由 insertChunk 生成）
     */
    private ChunkMappingDTO buildChunkMapping(KnowledgeConfigVO config, DocumentMappingDTO mapping,
                                              String sourceId, ChunkDraft draft,
                                              String chunkHash, String metadataJson) {
        ChunkMappingDTO chunk = new ChunkMappingDTO();
        chunk.setMappingId(mapping.getId());
        chunk.setConfigId(config.getId());
        chunk.setDatasetId(mapping.getDatasetId());
        chunk.setSourceId(sourceId);
        chunk.setChunkKey(draft.getKey());
        chunk.setChunkIndex(draft.getIndex());
        chunk.setChunkTitle(draft.getTitle());
        chunk.setContentText(draft.getText());
        chunk.setChunkHash(chunkHash);
        chunk.setMetadataJson(metadataJson);
        return chunk;
    }

    /**
     * Milvus 分区/source_type 路由：KO source_type 优先（promotion→ACTIVITY, product/sku→SKU），A 前缀兜底活动
     */
    private String routeMilvusSourceType(KoMetadata ko, String sourceId) {
        if (ko != null && StringUtils.hasText(ko.getSourceType())) {
            String t = ko.getSourceType().trim().toLowerCase();
            if (t.equals("promotion") || t.equals("activity")) {
                return "ACTIVITY";
            }
            if (t.equals("product") || t.equals("sku")) {
                return "SKU";
            }
        }
        return sourceId != null && sourceId.toUpperCase().startsWith("A") ? "ACTIVITY" : "SKU";
    }

    private String md5(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new BusinessException("MD5计算失败");
        }
    }
}
