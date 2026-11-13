# L2 领域层 — 知识库配置子域（config）

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-13：从 L1 下沉 Controller 方法表到此
> - 2026-05-19：KnowledgeConfigDO 新增 groupField/groupTemplate/groupMaxRecords 聚合字段
> - 2026-06-01：KnowledgeConfigService 新增 updateDatasetId（同步时自动回写 datasetId）

## Controller 方法

| 方法 | HTTP | 路径 | 调用目标 |
|------|------|------|---------|
| create | POST | /config/create | KnowledgeConfigBiz.createConfig |
| update | POST | /config/update | KnowledgeConfigBiz.updateConfig |
| getById | GET | /config/get | KnowledgeConfigBiz.getConfig |
| page | GET | /config/page | KnowledgeConfigBiz.pageConfig |
| delete | POST | /config/delete | KnowledgeConfigBiz.deleteConfig |

## 领域模型

| 模型 | 表名 | 用途 | 源码路径 |
|------|------|------|---------|
| KnowledgeConfigDO | ews_ai_knowledge_config | 知识库配置（datasetId、querySql、分块策略等） | dal/dataobject/ |
| KnowledgeDocumentMappingDO | ews_ai_knowledge_document_mapping | 源数据↔Dify文档映射（contentHash增量检测） | dal/dataobject/ |

## 调用链

```
KnowledgeConfigBiz → KnowledgeConfigService → KnowledgeConfigMapper
                                       ↘ KnowledgeDocumentMappingMapper
```

| 调用方 | 职责 | 关键行为 |
|--------|------|---------|
| KnowledgeConfigBiz | 配置CRUD编排 | Redis缓存（TTL 30min），写操作清缓存 |
| KnowledgeConfigService | 配置业务逻辑 | SQL注入校验、默认值、非空拷贝、updateDatasetId（同步时回写） |

## Mapper 速查

| Mapper | 关键查询 | 说明 |
|--------|---------|------|
| KnowledgeConfigMapper | selectPageByCondition / selectEnabled | 分页 + 启用配置 |
| KnowledgeDocumentMappingMapper | selectSyncedByConfigId / selectOrphanedByConfigId | 已同步映射 + 孤儿文档 |
