# 技术方案：知识库检索模式（retrieval_method）配置支持

## 一、项目概述

### 背景
当前创建 Dify Dataset 时，`retrieval_method` 参数未设置，走 Dify API 默认值（`semantic_search`）。业务需要能够自由控制每个知识库的检索模式（关键词/语义/全文/混合），因此需将 `retrieval_method` 纳入配置表管理。

### 目标
- `retrieval_method` 支持配置在 `ews_ai_knowledge_config` 表中，每条配置独立控制
- 创建 Dify Dataset 时传入 `retrieval_method`，影响新建 Dataset 的检索设置
- 存量 Dataset 不做回填/更新

---

## 二、系统架构

### 技术栈

| 组件 | 版本 | 用途 |
|------|------|------|
| Java | 11 | 运行时 |
| Spring Boot | 2.6.6 | 框架 |
| MyBatis-Plus | - | ORM |
| Dify API | v1 | 知识库管理 |

### 涉及模块的目录结构

```
ai-knowledge-server-model/
└── model/enums/
    └── RetrievalMethod.java          【新增】检索模式常量类

ai-knowledge-server-dal/
└── dal/dataobject/
    └── KnowledgeConfigDO.java        【修改】新增 retrievalMethod 字段

ai-knowledge-server-model/
└── model/request/
    ├── KnowledgeConfigCreateRequest.java  【修改】新增 retrievalMethod 字段
    └── KnowledgeConfigUpdateRequest.java  【修改】新增 retrievalMethod 字段

ai-knowledge-server-model/
└── model/vo/
    └── KnowledgeConfigVO.java        【修改】新增 retrievalMethod 字段

ai-knowledge-server-service/
└── service/impl/
    └── KnowledgeConfigServiceImpl.java  【修改】create() 中设置默认值

ai-knowledge-server-integration/
└── integration/
    └── DifyKnowledgeClient.java      【修改】createDataset() 传入 retrieval_method

ai-knowledge-server-biz/
└── biz/
    └── KnowledgeSyncBiz.java         【修改】ensureDatasetExists() 传递 retrievalMethod

deploy/sql/
└── init.sql                          【修改】DDL 新增字段
```

---

## 三、API 接口设计

本次**不新增接口**，在现有接口中扩展字段。

### 现有接口变更

#### POST /config/create — 创建配置

入参新增：

| 字段 | 类型 | 必填 | 默认值 | 说明 |
|------|------|------|--------|------|
| retrievalMethod | String | 否 | `semantic_search` | 检索模式：keyword_search / semantic_search / full_text_search / hybrid_search |

#### POST /config/update — 更新配置

入参新增：

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| retrievalMethod | String | 否 | 检索模式（可选覆盖） |

#### GET /config/{id} — 查询配置

出参新增：

| 字段 | 类型 | 说明 |
|------|------|------|
| retrievalMethod | String | 检索模式 |

---

## 四、数据库设计

### 修改现有表

```sql
ALTER TABLE `ews_ai_knowledge_config`
    ADD COLUMN `retrieval_method` VARCHAR(20) DEFAULT 'semantic_search' COMMENT '检索模式 keyword_search/semantic_search/full_text_search/hybrid_search'
    AFTER `indexing_technique`;
```

---

## 五、核心流程

### 创建配置 → 创建 Dify Dataset 调用链

```
1. KnowledgeConfigController.create(request)
2. → KnowledgeConfigServiceImpl.create(request)
3.     request.getRetrievalMethod() 为 null 时设置默认值 semantic_search
4.     BeanUtils.copyProperties → KnowledgeConfigDO
5.     KnowledgeConfigMapper.insert(configDO)

--- 同步时创建 Dataset ---

6. KnowledgeSyncBiz.executeFullSync()
7. → syncOneDataset(datasetName, configs)
8.   → ensureDatasetExists(datasetId, datasetName, configs)
9.     → difyKnowledgeClient.createDataset(difyDatasetName)  // 传入 retrievalMethod
10.      → DifyKnowledgeClient.createDataset()
11.        body.put("retrieval_method", config.getRetrievalMethod())
12.        POST /v1/datasets
```

### 关键决策点

- **retrievalMethod 为 null**：Service 层 `create()` 设置默认值 `semantic_search`
- **已有 Dataset**：`ensureDatasetExists()` 在 Dataset 已存在时**不更新** retrieval_method，仅新建时传入
- **ensureDatasetExists 传参**：从 `configs.get(0)` 取 `retrievalMethod` 传递（同一 datasetName 下多个 config 共享同一 Dataset，取第一个配置的值）

---

## 六、配置与部署

### DDL 执行

先执行 ALTER TABLE，再部署应用。DDL 与现有数据兼容（默认值 `semantic_search`）。

### 无新增配置项

`retrieval_method` 走配置表，不走 `application.yml` 或 Apollo。
