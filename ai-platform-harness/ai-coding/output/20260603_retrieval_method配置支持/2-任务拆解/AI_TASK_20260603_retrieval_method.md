# 任务拆解：retrieval_method 配置支持

> 关联技术方案：`1-技术文档/技术方案_retrieval_method配置支持.md`

## T01 — DDL 新增字段

- **描述**：`ews_ai_knowledge_config` 表新增 `retrieval_method` 列
- **涉及文件**：`deploy/sql/init.sql` 【修改】
- **依赖任务**：无
- **验收标准**：
  - ALTER TABLE 语句正确，VARCHAR(20)，DEFAULT 'semantic_search'，位置在 `indexing_technique` 之后

## T02 — 新增 RetrievalMethod 枚举常量类

- **描述**：参照 `IndexingTechnique` 风格，新建常量类
- **涉及文件**：`model/enums/RetrievalMethod.java` 【新增】
- **依赖任务**：无
- **验收标准**：
  - 4 个常量：`KEYWORD_SEARCH`、`SEMANTIC_SEARCH`、`FULL_TEXT_SEARCH`、`HYBRID_SEARCH`
  - 私有构造方法，`public static final String`

## T03 — DO / Request / VO 新增字段

- **描述**：全链路模型层补齐 `retrievalMethod` 字段
- **涉及文件**：
  - `KnowledgeConfigDO.java` 【修改】`@TableField("retrieval_method")`
  - `KnowledgeConfigCreateRequest.java` 【修改】新增字段 + 注释
  - `KnowledgeConfigUpdateRequest.java` 【修改】新增字段 + 注释
  - `KnowledgeConfigVO.java` 【修改】新增字段
- **依赖任务**：无
- **验收标准**：
  - 4 个文件均新增 `retrievalMethod` 字段，位置在 `indexingTechnique` 之后
  - DO 带注解，Request 带注释

## T04 — Service 层默认值处理

- **描述**：`KnowledgeConfigServiceImpl.create()` 中 `retrievalMethod` 为 null 时设置默认值
- **涉及文件**：`KnowledgeConfigServiceImpl.java` 【修改】
- **依赖任务**：T02、T03
- **验收标准**：
  - `create()` 方法中，`retrievalMethod == null` 时设为 `RetrievalMethod.SEMANTIC_SEARCH`
  - 与 `indexingTechnique` 默认值处理风格一致

## T05 — DifyKnowledgeClient.createDataset 传入 retrieval_method

- **描述**：创建 Dataset 时 body 中加入 `retrieval_method` 参数
- **涉及文件**：
  - `DifyKnowledgeClient.java` 【修改】`createDataset()` 方法签名新增参数
- **依赖任务**：T02
- **验收标准**：
  - `createDataset(name, retrievalMethod)` 接收参数
  - `body.put("retrieval_method", retrievalMethod)` 传入 Dify API
  - 调用方相应适配

## T06 — KnowledgeSyncBiz.ensureDatasetExists 透传 retrievalMethod

- **描述**：同步创建 Dataset 时，从配置中取出 `retrievalMethod` 传递给 `createDataset()`
- **涉及文件**：`KnowledgeSyncBiz.java` 【修改】
- **依赖任务**：T04、T05
- **验收标准**：
  - `ensureDatasetExists()` 从 `firstConfig.getRetrievalMethod()` 取值
  - 传递给 `difyKnowledgeClient.createDataset(difyDatasetName, retrievalMethod)`
