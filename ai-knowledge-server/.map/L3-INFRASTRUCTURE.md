# L3 基础设施层 — 持久化、缓存、外部集成

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-19：ews_ai_knowledge_config 新增 group_field/group_template/group_max_records；ews_ai_knowledge_document_mapping 新增 sync_mode
> - 2026-06-01：Dify API 新增 getDataset；DifyApiConfig 新增 datasetPrefix/embeddingModel/embeddingModelProvider/retryInterval；同步分布式锁 key ai:knowledge:sync:lock:{datasetId}

## 数据库

| 表名 | DO | 用途 |
|------|------|------|
| ews_ai_knowledge_config | KnowledgeConfigDO | 知识库配置 |
| ews_ai_knowledge_document_mapping | KnowledgeDocumentMappingDO | 文档映射 |
| ews_ai_knowledge_sync_record | SyncRecordDO | 同步记录 |
| ews_ai_sync_fail_detail | SyncFailDetailDO | 失败明细 |

| 项目 | 值 |
|------|------|
| 数据库 | ai_uat_db（127.0.0.1:3306） |
| ORM | MyBatis-Plus 3.5.2，驼峰映射 |
| DO基类 | BaseDO（id, createTime, updateTime, createBy, updateBy） |

## 缓存

| Key | TTL | 用途 | 操作方 |
|-----|-----|------|--------|
| `ai:knowledge:config:{id}` | 30min | 配置缓存 | KnowledgeConfigBiz（Cache Aside） |
| `ai:knowledge:sync:lock:{datasetId}` | 30min | 同步分布式锁（per-dataset） | KnowledgeSyncBiz（SET NX） |

| 项目 | 值 |
|------|------|
| Redis模式 | Sentinel（mymaster，127.0.0.1:26382） |

## 外部集成 — Dify AI

| 方法 | API | 说明 |
|------|-----|------|
| createDataset | POST /v1/datasets | 创建数据集（指定 embedding 模型） |
| getDataset | GET /v1/datasets/{id} | 获取 Dataset 信息（验证是否存在） |
| createDocumentByText | POST /v1/datasets/{id}/document/create_by_text | 文本创建文档 |
| deleteDocument | DELETE /v1/datasets/{id}/documents/{id} | 删除文档 |

| 项目 | 值 |
|------|------|
| baseUrl | http://mystore-ai.example.internal |
| 超时 | connect 5s / read 30s |
| 重试 | 指数退避+随机抖动，最大3次，自动处理429 |
| datasetPrefix | Dify Dataset 名称前缀（DifyApiConfig.datasetPrefix） |
| embeddingModel | Qwen/Qwen3-Embedding-8B（DifyApiConfig） |
| embeddingModelProvider | langgenius/siliconflow/siliconflow（DifyApiConfig） |

## 任务调度

| 任务 | 类 | 触发规则 |
|------|------|---------|
| 每日同步 | KnowledgeDailySyncJob | 每日 2:00-6:00，每30分钟（PowerJob） |
