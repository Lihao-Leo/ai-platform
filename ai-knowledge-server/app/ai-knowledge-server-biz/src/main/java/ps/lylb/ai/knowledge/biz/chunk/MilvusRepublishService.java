package ps.lylb.ai.knowledge.biz.chunk;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.integration.milvus.MilvusKnowledgePublisher;
import ps.lylb.ai.knowledge.model.dto.ChunkMappingDTO;
import ps.lylb.ai.knowledge.service.KnowledgeSyncService;
import ps.lylb.ai.knowledge.util.BusinessException;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Milvus 补发服务（对账语义）
 * 场景：批次成功才有发布物——超时/中断/发布失败的批次，其 chunk 已入库但 Milvus 缺数据，
 * 且下次同步因 hash 未变全部 skip、永远不再收集。补发按 config 读取全部已同步块，
 * 按主体聚合后重走 publishSources（幂等：Milvus 按主键 upsert 覆盖）。
 */
@Slf4j
@Service
public class MilvusRepublishService {

    @Resource
    private KnowledgeSyncService knowledgeSyncService;

    /** Milvus 发布器（milvus.enabled=true 时装配） */
    @Resource
    private ObjectProvider<MilvusKnowledgePublisher> milvusPublisherProvider;

    /** ES 发布器（es.enabled=true 时装配） */
    @Resource
    private ObjectProvider<ps.lylb.ai.knowledge.integration.es.EsKnowledgePublisher> esPublisherProvider;

    /**
     * 按配置补发全部已同步主体到 Milvus
     *
     * @return 补发主体数
     */
    public int republish(Long configId) {
        MilvusKnowledgePublisher publisher = milvusPublisherProvider.getIfAvailable();
        if (publisher == null) {
            throw new BusinessException("Milvus 未启用（milvus.enabled=false）");
        }
        List<ChunkMappingDTO> chunks = knowledgeSyncService.listSyncedChunksByConfigId(configId);
        if (chunks.isEmpty()) {
            throw new BusinessException("该配置无已同步块，先执行同步");
        }
        // 按主体聚合：embedding=块向量均值（publishSources 内部处理），标量取主体首块的元数据
        Map<String, List<ChunkMappingDTO>> bySource = new LinkedHashMap<>();
        for (ChunkMappingDTO chunk : chunks) {
            bySource.computeIfAbsent(chunk.getSourceId(), k -> new ArrayList<>()).add(chunk);
        }
        List<MilvusKnowledgePublisher.SourceDoc> docs = new ArrayList<>(bySource.size());
        for (Map.Entry<String, List<ChunkMappingDTO>> entry : bySource.entrySet()) {
            List<ChunkMappingDTO> sourceChunks = entry.getValue();
            String metadataJson = sourceChunks.get(0).getMetadataJson();
            KoMetadataView view = StringUtilsSafe(metadataJson);
            docs.add(MilvusKnowledgePublisher.SourceDoc.builder()
                    .sourceId(entry.getKey())
                    .sourceType(routeType(view, entry.getKey()))
                    .storeScope(view.storeScope)
                    .status(view.status)
                    .brandId(view.brand)
                    .categoryPath(view.category)
                    .chunkTexts(sourceChunks.stream().map(ChunkMappingDTO::getContentText).collect(java.util.stream.Collectors.toList()))
                    .build());
        }
        publisher.publishSources(docs);
        ps.lylb.ai.knowledge.integration.es.EsKnowledgePublisher esPublisher =
                esPublisherProvider.getIfAvailable();
        if (esPublisher != null) {
            List<ps.lylb.ai.knowledge.integration.es.EsKnowledgePublisher.SourceDoc> esDocs =
                    new ArrayList<>(docs.size());
            for (MilvusKnowledgePublisher.SourceDoc doc : docs) {
                esDocs.add(ps.lylb.ai.knowledge.integration.es.EsKnowledgePublisher.SourceDoc.builder()
                        .sourceId(doc.getSourceId()).sourceType(doc.getSourceType())
                        .storeScope(doc.getStoreScope()).status(doc.getStatus())
                        .brandId(doc.getBrandId()).categoryPath(doc.getCategoryPath())
                        .chunkTexts(doc.getChunkTexts()).build());
            }
            esPublisher.publishSources(esDocs);
        }
        log.info("Milvus补发完成: configId={}, sources={}", configId, docs.size());
        return docs.size();
    }

    /** 元数据视图（chunk_mapping.metadata_json 解析，缺失给默认值） */
    private KoMetadataView StringUtilsSafe(String metadataJson) {
        KoMetadataView view = new KoMetadataView();
        view.storeScope = "*";
        view.status = "";
        view.brand = "";
        view.category = "";
        if (metadataJson != null && !metadataJson.isEmpty()) {
            try {
                com.alibaba.fastjson.JSONObject obj = JSON.parseObject(metadataJson);
                view.storeScope = valueOr(obj, "storeScope", "*");
                view.status = valueOr(obj, "status", "");
                view.brand = valueOr(obj, "brand", "");
                view.category = valueOr(obj, "category", "");
            } catch (Exception ignore) {
                // 元数据损坏按默认值补发
            }
        }
        return view;
    }

    private String valueOr(com.alibaba.fastjson.JSONObject obj, String key, String def) {
        String v = obj.getString(key);
        return v == null || v.isEmpty() ? def : v;
    }

    private String routeType(KoMetadataView view, String sourceId) {
        if (sourceId != null && sourceId.toUpperCase().startsWith("A")) {
            return "ACTIVITY";
        }
        return "SKU";
    }

    private static class KoMetadataView {
        String storeScope;
        String status;
        String brand;
        String category;
    }
}
