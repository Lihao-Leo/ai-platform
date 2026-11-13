# L1 入口层 — Controller、DTO

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-13：新增 DocumentMappingDTO（DO不泄漏到Service接口）
> - 2026-05-13：方案A重构——方法表下沉到 L2，L1 只保留 Controller 级别总览

## Controller 总览

| Controller | 路径前缀 | 方法数 | 说明 | 详情 |
|------------|---------|-------|------|------|
| KnowledgeConfigController | /config | 5 | 配置 CRUD | → [L2-DOMAIN-CONFIG](L2-DOMAIN-CONFIG.md) |
| SyncRecordController | /sync-record | 3 | 同步触发 + 记录查询 | → [L2-DOMAIN-SYNC](L2-DOMAIN-SYNC.md) |
| SyncFailDetailController | /sync-fail | 1 | 失败明细查询 | → [L2-DOMAIN-SYNC](L2-DOMAIN-SYNC.md) |

## DTO 速查

| DTO | 用途 | 源码路径 |
|-----|------|---------|
| KnowledgeConfigCreateRequest | 创建配置 | model/request/ |
| KnowledgeConfigUpdateRequest | 更新配置（id必填，其余可选） | model/request/ |
| KnowledgeConfigPageRequest | 配置分页（datasetName模糊、syncEnabled） | model/request/ |
| SyncRecordPageRequest | 同步记录分页（datasetName、status） | model/request/ |
| SyncFailDetailPageRequest | 失败明细分页（recordId必填） | model/request/ |
| KnowledgeConfigVO | 配置响应 | model/vo/ |
| SyncRecordVO | 同步记录响应 | model/vo/ |
| SyncFailDetailVO | 失败明细响应 | model/vo/ |
| DocumentMappingDTO | 文档映射（Service接口层） | model/dto/ |

## 枚举

| 枚举 | 值 | 用途 |
|------|------|------|
| SyncStatus | 文档：SYNCED, PENDING, FAILED, DELETED, RETRIED, IGNORED / 记录：RUNNING, SUCCESS | 同步状态 |
| ChunkMode | automatic, custom | 分块模式 |
| IndexingTechnique | high_quality, economy | 索引方式 |
