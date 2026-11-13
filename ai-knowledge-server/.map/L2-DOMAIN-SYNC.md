# L2 领域层 — 同步子域（sync）

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-13：新增 DocumentMappingDTO，Biz↔Service 间使用 DTO 替代 DO
> - 2026-05-13：从 L1 下沉 Controller 方法表到此
> - 2026-05-19：同步支持聚合模式（syncMode=AGGREGATED），KnowledgeSyncBiz 新增聚合分支
> - 2026-06-01：同步流程重构 — 两阶段（推送+孤儿检测）、per-dataset锁、Dataset自动创建、keyset分页、超时控制、中断信号处理

## Controller 方法

### SyncRecordController（/sync-record）

| 方法 | HTTP | 路径 | 调用目标 |
|------|------|------|---------|
| triggerSync | POST | /sync-record/sync | KnowledgeSyncBiz.executeFullSync |
| page | GET | /sync-record/page | SyncRecordBiz.page |
| getById | GET | /sync-record/get | SyncRecordBiz.getById |

### SyncFailDetailController（/sync-fail）

| 方法 | HTTP | 路径 | 调用目标 |
|------|------|------|---------|
| page | GET | /sync-fail/page | SyncFailDetailBiz.page |

## 领域模型

| 模型 | 表名 | 用途 | 源码路径 |
|------|------|------|---------|
| SyncRecordDO | ews_ai_knowledge_sync_record | 同步记录（状态、统计、耗时） | dal/dataobject/ |
| SyncFailDetailDO | ews_ai_sync_fail_detail | 同步失败明细（sourceId、failReason） | dal/dataobject/ |
| SyncResult | （无表） | 同步统计DTO（各计数 + activeSourceIds） | model/dto/ |
| DocumentMappingDTO | （无表） | 文档映射DTO，Service接口层替代DO | model/dto/ |

## 调用链

```
SyncRecordController → KnowledgeSyncBiz →[DocumentMappingDTO]→ KnowledgeSyncService → KnowledgeDocumentMappingMapper
                                               ↘ SyncRecordService → SyncRecordMapper
                                               ↘ DifyKnowledgeClient（createDataset/getDataset/createDocumentByText/deleteDocument）
                                               ↘ KnowledgeConfigService（listEnabled/updateDatasetId）
SyncRecordController → SyncRecordBiz → SyncRecordService → SyncRecordMapper
SyncFailDetailController → SyncFailDetailBiz → SyncRecordService → SyncFailDetailMapper
KnowledgeDailySyncJob → KnowledgeSyncBiz（同上）
```

| 调用方 | 职责 | 关键行为 |
|--------|------|---------|
| KnowledgeSyncBiz | 同步核心编排 | Dataset自动创建/恢复、per-dataset分布式锁、keyset分页JDBC流式读取、MD5增量检测、模式切换检测+清理、中断信号处理、per-dataset超时(20min)、两阶段(推送+孤儿检测) |
| SyncRecordBiz | 记录查询 | 纯查询编排 |
| SyncFailDetailBiz | 失败明细查询 | 纯查询编排 |

## 同步核心流程（KnowledgeSyncBiz.executeFullSync）

```
listEnabled() → 按 datasetName 分组 → for each dataset:
  ensureDatasetExists()（自动创建或恢复 Dataset，回写 datasetId）
  → per-dataset 分布式锁（Redis SET NX, TTL 30min）
  → 检查 RUNNING 记录防重入
  → 创建 RUNNING 记录
  → 阶段1：for each config（按 datasetName 分组后循环）
       [模式切换检测] syncMode不一致 → cleanupAllMappings（删除旧映射+旧Dify文档） → 全量重建
       [逐条模式] keyset 分页（WHERE id > lastId LIMIT 5000）→ 逐条MD5 → Dify推送
       [聚合模式] keyset 分页 → 跨批分组 carry-over → 按 maxRecords 拆分 → 整体MD5 → Dify推送
       → 收集每个 config 的 activeSourceIds
  → 阶段2：for each config → detectAndDeleteOrphans（复用阶段1 activeSourceIds）
  → 更新记录状态(SUCCESS/FAILED) + 统计 → 释放锁

中断信号：Thread.interrupted() 检查（for each dataset / 逐条循环 / 聚合分组）
超时控制：per-dataset 20分钟超时（BusinessException 中断）
```

## Mapper 速查

| Mapper | 关键查询 | 说明 |
|--------|---------|------|
| SyncRecordMapper | selectRunningByDatasetId / selectPageByCondition | 防重入 + 分页 |
| SyncFailDetailMapper | selectPageByRecordId | 失败明细分页 |
