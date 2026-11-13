# AI 开发任务单

## 📋 基本信息
- **需求名称**：知识库同步 - 核心同步逻辑（PowerJob 定时任务）
- **需求日期**：2026-04-30
- **目标服务**：☐ ai-gateway　　☑ ai-knowledge-server
- **关联技术方案**：`docs/技术方案_知识库同步.md`

## 🎯 本次需要实现的功能
1. KnowledgeDailySyncJob：PowerJob 定时任务入口（Cron: `0 0/30 2-6 * * ?`），实现 BasicProcessor 接口
2. 同步触发入口：通过 SyncRecordController.triggerSync() 也可手动触发（POST /sync-record/sync）
3. 阶段零 - 前置检查：检查 sync_record 有无同 dataset 的 RUNNING 记录（分布式锁 `ai:knowledge:sync:lock:{configId}`，TTL 30min）
4. 阶段零 - 初始化：读取 sync_enabled=1 的配置，按 dataset_name 分组；dataset_id 为空时自动创建并回填
5. 阶段一 - 增量推送（核心流程）：
   - JDBC 流式读取北极星数仓（执行 query_sql）
   - 逐行处理：content_template 模板拼装 → MD5 计算
   - 查询已有映射（document_mapping），对比 content_hash：
     - 无映射 → Dify create_by_text → 写入映射
     - hash 相同 → 跳过
     - hash 不同 → Dify DELETE 旧文档 → Dify create_by_text → 更新映射
   - 单条失败不中断，记录到 sync_fail_detail
6. 阶段二 - 删除检测：查找 SYNCED 且 source_id NOT IN found 集合的映射 → Dify DELETE → 标记 DELETED
7. 记录 sync_record（total_count / insert_count / update_count / skip_count / delete_count / fail_count / cost_ms）

## 📦 需要新增/修改的文件

### knowledge-server
| 层 | 文件 | 新增/修改 |
|---|---|---|
| Controller | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Biz | biz/KnowledgeSyncBiz.java | ☑ 新增　☐ 修改 |
| Job | biz/job/KnowledgeDailySyncJob.java | ☑ 新增　☐ 修改 |
| Service | service/KnowledgeConfigService.java | ☑ 新增　☐ 修改 |
| Service | service/impl/KnowledgeConfigServiceImpl.java | ☑ 新增　☐ 修改 |
| Service | service/KnowledgeSyncService.java | ☑ 新增　☐ 修改 |
| Service | service/impl/KnowledgeSyncServiceImpl.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | | ☐ 新增　☐ 修改　☑ 不涉及 |
| DO | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Mapper + XML | | ☐ 新增　☐ 修改　☑ 不涉及 |
| integration | | ☐ 新增　☐ 修改　☑ 不涉及 |

### ai-gateway
| 类型 | 文件 | 新增/修改 |
|---|---|---|
| Filter | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Config | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Error | | ☐ 新增　☐ 修改　☑ 不涉及 |

### 数据库
- [ ] 新增 DDL
- [ ] 修改表结构
- [☑] 不涉及

## 🔗 调用层级图

```
┌──────────────────────────────────────────────────────────────────────────┐
│  PowerJob                                                                │
│    │ Cron: 0 0/30 2-6 * * ? (每天 02:00~06:00，每 30 分钟)               │
│    ▼                                                                     │
│  KnowledgeDailySyncJob (biz/job 层)                                      │
│    │  process() → 返回 ProcessResult                                     │
│    ▼                                                                     │
│  KnowledgeSyncBiz (biz 层 — 编排)                                        │
│    │                                                                     │
│    ├── 阶段0: 前置检查 & 初始化                                           │
│    │     ├── KnowledgeConfigService.listEnabled()  ─→ Mapper             │
│    │     ├── SyncRecordService.getRunning()        ─→ Mapper             │
│    │     ├── Redis SETNX sync:lock:{configId}      ─→ Redis             │
│    │     └── DifyKnowledgeClient.createDataset()   ─→ Dify API          │
│    │                                                                     │
│    ├── 阶段1: 增量推送（逐知识库）                                        │
│    │     ├── DataSourceConfig(JDBC) → 数仓 query_sql ─→ PolarisDW       │
│    │     │     流式读取 ResultSet                                         │
│    │     │     ├── 模板拼装 content_template → contentText               │
│    │     │     ├── MD5(contentText) → contentHash                        │
│    │     │     └── 收录 sourceId 到 foundSourceIds 集合                   │
│    │     │                                                               │
│    │     ├── MappingService.getBySourceId()  ─→ Mapper                   │
│    │     │     ├── 无映射(新增):                                          │
│    │     │     │     DifyKnowledgeClient.createDocumentByText() → Dify   │
│    │     │     │     MappingService.insert()  ─→ Mapper                  │
│    │     │     ├── hash相同(跳过): skipCount++                           │
│    │     │     └── hash不同(更新):                                        │
│    │     │           DifyKnowledgeClient.deleteDocument() → Dify         │
│    │     │           DifyKnowledgeClient.createDocumentByText() → Dify   │
│    │     │           MappingService.update()  ─→ Mapper                  │
│    │     │                                                               │
│    │     └── 单条异常:                                                    │
│    │           SyncFailDetailService.insert()  ─→ Mapper                 │
│    │           failCount++; continue                                     │
│    │                                                                     │
│    ├── 阶段2: 删除检测                                                   │
│    │     └── MappingService.selectOrphaned(foundSourceIds) ─→ Mapper     │
│    │           DifyKnowledgeClient.deleteDocument() → Dify               │
│    │           MappingService.markDeleted()  ─→ Mapper                   │
│    │                                                                     │
│    └── 收尾                                                              │
│          SyncRecordService.updateResult()  ─→ Mapper                     │
│          Redis DEL sync:lock:{configId}   ─→ Redis                      │
│          RocketMQ send SYNC_COMPLETED/FAILED  ─→ MQ                     │
└──────────────────────────────────────────────────────────────────────────┘
```

## 📝 核心伪代码

### KnowledgeDailySyncJob（biz/job 包下）

```java
@Slf4j
@Component
public class KnowledgeDailySyncJob implements BasicProcessor {

    @Resource
    private KnowledgeSyncBiz knowledgeSyncBiz;

    @Override
    public ProcessResult process(TaskContext taskContext) {
        try {
            log.info("知识库同步任务开始执行");
            knowledgeSyncBiz.executeFullSync();
            log.info("知识库同步任务执行完成");
            return new ProcessResult(true, "同步完成");
        } catch (Exception e) {
            log.error("知识库同步任务执行失败", e);
            return new ProcessResult(false, "同步失败: " + e.getMessage());
        }
    }
}
```

### KnowledgeSyncBiz（核心编排逻辑）

```java
@Component @Slf4j
public class KnowledgeSyncBiz {

    @Resource
    private KnowledgeConfigService configService;
    @Resource
    private KnowledgeSyncService syncService;
    @Resource
    private SyncRecordService syncRecordService;
    @Resource
    private DifyKnowledgeClient difyClient;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private DataSource polarisDataSource;   // 北极星数仓数据源

    /** 主入口 */
    public void executeFullSync() {
        // ── 阶段零：读取所有启用的配置 ──
        List<KnowledgeConfigDO> configs = configService.listEnabled();
        if (configs.isEmpty()) {
            log.info("[Sync] 无启用的同步配置，跳过");
            return;
        }

        // 按 dataset_name 分组（同名复用同一知识库）
        Map<String, List<KnowledgeConfigDO>> grouped = configs.stream()
            .collect(Collectors.groupingBy(KnowledgeConfigDO::getDatasetName));

        for (Map.Entry<String, List<KnowledgeConfigDO>> entry : grouped.entrySet()) {
            String datasetName = entry.getKey();
            List<KnowledgeConfigDO> datasetConfigs = entry.getValue();
            syncOneDataset(datasetName, datasetConfigs);
        }
    }

    /** 同步单个知识库（含多个配置） */
    private void syncOneDataset(String datasetName, List<KnowledgeConfigDO> configs) {
        // 取第一个配置的 datasetId（同组共享）
        KnowledgeConfigDO primaryConfig = configs.get(0);
        String datasetId = primaryConfig.getDatasetId();

        try {
            // ── 前置：自动创建知识库 ──
            if (StringUtils.isBlank(datasetId)) {
                DifyDatasetResponse resp = difyClient.createDataset(datasetName);
                datasetId = resp.getId();
                // 回填所有同组配置的 datasetId
                for (KnowledgeConfigDO c : configs) {
                    configService.updateDatasetId(c.getId(), datasetId);
                }
                log.info("[Sync] 知识库自动创建 datasetName={}, datasetId={}", datasetName, datasetId);
            }

            // ── 前置：检查是否有运行中的任务 ──
            SyncRecordDO runningRecord = syncRecordService.getRunningByDatasetId(datasetId);
            if (runningRecord != null) {
                log.warn("[Sync] 知识库 {} 有运行中任务 recordId={}, 跳过", datasetName, runningRecord.getId());
                return;
            }

            // ── 前置：分布式锁 ──
            String lockKey = "ai:knowledge:sync:lock:" + datasetId;
            Boolean locked = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey, "1", 30, TimeUnit.MINUTES);
            if (locked == null || !locked) {
                log.warn("[Sync] 获取分布式锁失败 datasetId={}", datasetId);
                return;
            }

            // ── 创建 sync_record ──
            Long recordId = syncRecordService.createRecord(datasetId, datasetName);

            // ── 统计计数器 ──
            int totalCount = 0, insertCount = 0, updateCount = 0,
                skipCount = 0, deleteCount = 0, failCount = 0;
            long startTime = System.currentTimeMillis();
            Set<String> allFoundSourceIds = new HashSet<>();

            try {
                // ── 阶段一：逐配置增量推送 ──
                for (KnowledgeConfigDO config : configs) {
                    SyncResult result = syncOneConfig(datasetId, config);
                    totalCount += result.totalCount;
                    insertCount += result.insertCount;
                    updateCount += result.updateCount;
                    skipCount += result.skipCount;
                    failCount += result.failCount;
                    allFoundSourceIds.addAll(result.foundSourceIds);
                }

                // ── 阶段二：删除检测 ──
                deleteCount = syncService.detectAndDeleteOrphans(
                    datasetId, configs.get(0).getId(), allFoundSourceIds);

                // ── 更新 sync_record = SUCCESS ──
                long costMs = System.currentTimeMillis() - startTime;
                syncRecordService.updateSuccess(recordId,
                    totalCount, insertCount, updateCount, skipCount, deleteCount, failCount, costMs);

                log.info("[Sync] 同步完成 datasetName={}, total={}, ins={}, upd={}, skip={}, del={}, fail={}, cost={}ms",
                    datasetName, totalCount, insertCount, updateCount, skipCount, deleteCount, failCount, costMs);

            } catch (Exception e) {
                long costMs = System.currentTimeMillis() - startTime;
                syncRecordService.updateFailed(recordId, e.getMessage(), costMs);
                log.error("[Sync] 同步异常 datasetName={}", datasetName, e);
                throw e;
            } finally {
                stringRedisTemplate.delete(lockKey);
            }

        } catch (Exception e) {
            log.error("[Sync] 知识库同步失败 datasetName={}", datasetName, e);
        }
    }

    /** 单个配置的增量推送 */
    private SyncResult syncOneConfig(String datasetId, KnowledgeConfigDO config) {
        int totalCount = 0, insertCount = 0, updateCount = 0, skipCount = 0, failCount = 0;
        Set<String> foundSourceIds = new HashSet<>();

        // 查询已有映射，构建 sourceId → Mapping 快速查找
        List<KnowledgeDocumentMappingDO> existingMappings =
            syncService.listSyncedByConfigId(datasetId, config.getId());
        Map<String, KnowledgeDocumentMappingDO> mappingMap = existingMappings.stream()
            .collect(Collectors.toMap(KnowledgeDocumentMappingDO::getSourceId, m -> m));

        // ── JDBC 流式读取数仓 ──
        try (Connection conn = polarisDataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 config.getQuerySql(), ResultSet.TYPE_FORWARD_ONLY, ResultSet.CONCUR_READ_ONLY)) {
             // MySQL 流式读取: https://dev.mysql.com/doc/connector-j/8.0/en/connector-j-reference-implementation-notes.html
             ps.setFetchSize(Integer.MIN_VALUE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    totalCount++;
                    try {
                        // 取 sourceId
                        String sourceId = rs.getString(config.getSourceIdField());
                        foundSourceIds.add(sourceId);

                        // 模板拼装：将 SQL 列值替换到模板占位符
                        String contentText = renderTemplate(config.getContentTemplate(), rs);
                        String contentHash = DigestUtils.md5Hex(contentText);

                        // 增量检测
                        KnowledgeDocumentMappingDO existing = mappingMap.get(sourceId);
                        if (existing == null) {
                            // ── 新增 ──
                            DifyDocumentResponse resp = difyClient.createDocumentByText(
                                datasetId, sourceId, contentText,
                                config.getChunkMode(), config.getChunkSeparator(),
                                config.getChunkMaxTokens(), config.getIndexingTechnique());
                            syncService.insertMapping(datasetId, config.getId(), sourceId,
                                null /* sourceTitle */, resp.getDocument().getId(), contentHash, contentText);
                            insertCount++;

                        } else if (contentHash.equals(existing.getContentHash())) {
                            // ── 无变化，跳过 ──
                            skipCount++;

                        } else {
                            // ── 有变化，先删旧再建新 ──
                            difyClient.deleteDocument(datasetId, existing.getDifyDocumentId());
                            DifyDocumentResponse resp = difyClient.createDocumentByText(
                                datasetId, sourceId, contentText,
                                config.getChunkMode(), config.getChunkSeparator(),
                                config.getChunkMaxTokens(), config.getIndexingTechnique());
                            syncService.updateMapping(existing.getId(),
                                resp.getDocument().getId(), contentHash, contentText);
                            updateCount++;
                        }

                    } catch (Exception e) {
                        // ── 单条失败不中断 ──
                        failCount++;
                        String sourceId = rs.getString(config.getSourceIdField());
                        log.warn("[Sync] 单条处理失败 sourceId={}", sourceId, e);
                        syncService.insertFailDetail(/* recordId */, sourceId, null, e.getMessage());
                    }
                }
            }
        } catch (SQLException e) {
            log.error("[Sync] 数仓查询失败 configId={}", config.getId(), e);
            throw new BusinessException("数仓查询失败: " + e.getMessage());
        }

        return new SyncResult(totalCount, insertCount, updateCount, skipCount, failCount, foundSourceIds);
    }

    /** 模板拼装：将 ${column_name} 替换为 ResultSet 中对应值 */
    private String renderTemplate(String template, ResultSet rs) throws SQLException {
        // 正则匹配 ${xxx}，逐个替换为 rs.getString("xxx")
        Matcher matcher = Pattern.compile("\\$\\{(\\w+)}").matcher(template);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String columnName = matcher.group(1);
            String value = StringUtils.defaultString(rs.getString(columnName), "");
            matcher.appendReplacement(sb, value);
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    @Data @AllArgsConstructor
    private static class SyncResult {
        int totalCount, insertCount, updateCount, skipCount, failCount;
        Set<String> foundSourceIds;
    }
}
```

### DataSource 注入

```java
// KnowledgeSyncBiz 中直接通过 @Resource 注入 DataSource
// 无需单独配置 DataSourceConfig，通过 application.yml 中 spring.datasource 配置即可
@Resource
private DataSource dataSource;
```

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 技术规约 → `.ai-harness/04_tech_std.md`（MySQL + Redis + RocketMQ）
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）
- [ ] Job → Biz → Service → Mapper 分层调用，不跨层
- [ ] 分布式锁防并发（Redis SETNX + TTL）
- [ ] JDBC 流式读取，不一次性加载大结果集到内存
- [ ] MD5 增量检测：hash 相同跳过，hash 不同先删旧再建新
- [ ] 单条失败不中断，记录 sync_fail_detail
- [ ] 同步完成后记录 sync_record（含各计数和耗时）
- [ ] 异常处理（BusinessException，不暴露堆栈）
- [ ] 日志输出（@Slf4j 占位符，不拼接字符串）
- [ ] SQL 安全（#{} 禁止 ${}）
- [ ] 不跨层调用（DO 不出 dal 层）
- [ ] 敏感信息不暴露（不记录 Dify API Key / 数仓密码）
- [ ] 无魔法值（状态值用常量或枚举注释说明：PENDING/SYNCED/FAILED/DELETED / RUNNING/SUCCESS/FAILED）
- [ ] Harness 代码未修改
