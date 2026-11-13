# ai-knowledge-server 项目总览

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-13：新增 DocumentMappingDTO（DO不出Service接口）
> - 2026-05-19：新增文档聚合同步模式（groupField/groupTemplate/groupMaxRecords）
> - 2026-06-01：同步流程重构（两阶段推送+孤儿检测、per-dataset锁、Dataset自动创建、keyset分页、超时控制）；Dify API 新增 getDataset；KnowledgeConfigService 新增 updateDatasetId

## 技术栈

| 类型 | 技术 | 版本 |
|------|------|------|
| 语言 | Java | 11 |
| 框架 | Spring Boot | 2.6.6 |
| ORM | MyBatis-Plus | 3.5.2 |
| 连接池 | HikariCP | (Spring Boot内含) |
| 缓存 | Redis (Lettuce) | Sentinel 模式 |
| 服务注册 | Nacos | (Apollo 配置中心) |
| 任务调度 | PowerJob | 4.3.3 |
| 外部集成 | Dify AI | (OkHttp/RestTemplate) |
| 对象映射 | Orika | (Dal→VO 转换) |
| JSON | FastJSON | 1.2.83 |
| 加密 | Jasypt | PBEWithMD5AndDES |
| 简化代码 | Lombok | (父POM管理) |
| 日志 | SLF4J | (Spring Boot内含) |

## 服务形态

Harness 单体服务 — Controller → Biz → Service → Mapper（标准 Harness 分层）

## 服务信息

| 项目 | 值 |
|------|------|
| 服务端口 | 9005 |
| Context Path | /ai/knowledge |
| 应用名 | ai-knowledge-server |
| PowerJob akka-port | 2777 |
| PowerJob server | 127.0.0.1:38352 |

## 业务能力

3 个 Controller（9 个接口），详见 → [L1-ENTRY.md](L1-ENTRY.md)

## 调用链概览

```
知识库配置管理（CRUD）：
KnowledgeConfigController → KnowledgeConfigBiz → KnowledgeConfigService → KnowledgeConfigMapper
                                               ↘ Redis Cache（TTL 30min）

同步任务触发（两阶段流程）：
阶段1 — 数据推送：
  KnowledgeSyncBiz.executeFullSync
    → ensureDatasetExists（Dataset 自动创建/恢复）
    → per-dataset 分布式锁 + RUNNING 记录防重入
    → for each config:
        [模式切换检测] → cleanupAllMappings（删除旧映射+旧 Dify 文档）
        [逐条模式] keyset 分页 JDBC 流式读取 → MD5 增量检测 → Dify 推送
        [聚合模式] keyset 分页 → 跨批分组 carry-over → maxRecords 拆分 → MD5 → Dify 推送
阶段2 — 孤儿检测（复用阶段1收集的 activeSourceIds）：
    → KnowledgeSyncService.detectAndDeleteOrphans
    → 更新记录状态（SUCCESS/FAILED） → 释放锁

调用方：
  SyncRecordController → KnowledgeSyncBiz
  KnowledgeDailySyncJob → KnowledgeSyncBiz
  KnowledgeSyncBiz → KnowledgeSyncService → KnowledgeDocumentMappingMapper
                     ↘ SyncRecordService → SyncRecordMapper
                     ↘ DifyKnowledgeClient（createDataset / getDataset / createDocumentByText / deleteDocument）
                     ↘ KnowledgeConfigService（listEnabled / updateDatasetId）
```

## 领域子域

| 子域 | 核心模型 | 领域服务 | 仓储(Mapper) |
|------|---------|---------|-------------|
| config（配置） | KnowledgeConfigDO, KnowledgeDocumentMappingDO | KnowledgeConfigService | KnowledgeConfigMapper, KnowledgeDocumentMappingMapper |
| sync（同步） | SyncRecordDO, SyncFailDetailDO | KnowledgeSyncService, SyncRecordService | SyncRecordMapper, SyncFailDetailMapper |

**聚合模式**：配置 groupField 后，多条记录按分组值聚合为一个 Dify 文档，映射表 sourceId 存分组值（如"澜雪"），syncMode=AGGREGATED。无 groupField 则逐条模式，syncMode=PER_RECORD。

## 外部依赖

| 依赖 | 用途 |
|------|------|
| MySQL (ai_uat_db) | 知识库配置、同步记录、失败明细、文档映射 |
| Redis (Sentinel) | 配置缓存（key: `ai:knowledge:config:{id}`，TTL 30min） |
| Dify AI Platform | 知识库/文档的创建、更新、删除 |
| PowerJob | 定时同步调度（每日 2:00-6:00 每30分钟） |

## 模块结构

```
ai-knowledge-server-web/                    # Web 层 — 启动 + Controller
app/
├── ai-knowledge-server-biz/                # Biz 层 — 业务编排（缓存、分布式锁、同步流程）
│   └── job/                                # PowerJob 定时任务
├── core/
│   ├── ai-knowledge-server-service/        # Service 层 — 业务逻辑（DO转换、默认值）
│   │   └── impl/                           # Service 实现
│   └── ai-knowledge-server-model/          # Model 层 — DTO、VO、枚举、BaseDO
│       ├── request/                        # 请求 DTO
│       ├── vo/                             # 响应 VO
│       ├── dto/                            # 内部 DTO
│       └── enums/                          # 枚举定义
├── common/
│   ├── ai-knowledge-server-dal/            # Dal 层 — DO + Mapper + XML
│   │   ├── dataobject/                     # 数据对象（DO）
│   │   └── mapper/                         # MyBatis Mapper
│   └── ai-knowledge-server-util/           # 工具层 — Result、异常、分页、BeanHelper
└── service/
    ├── ai-knowledge-server-integration/    # Integration 层 — 外部服务集成（Dify）
    │   ├── config/                         # 集成配置
    │   └── dify/                           # Dify API DTO
    └── ai-knowledge-server-facade/         # Facade 层 —（空，预留）
```

## 加载规则

| 任务类型 | 必读层 | 按需加载层 | 原因 |
|---------|-------|----------|------|
| 配置 CRUD | L0 + L1-ENTRY + L2-CONFIG + L3 | — | 完整链路 |
| 同步任务相关 | L0 + L1-ENTRY + L2-SYNC + L3 | L2-CONFIG（读取配置） | 同步依赖配置数据 |
| Dify 集成 | L0 + L3 | L2-SYNC | 只需了解客户端和配置 |
| Bug 排查 | L0 + L1（看入口） | 根据调用链逐层深入 | 先定位入口 |
| 新增领域 | L0 + 全部 L1 + 全部 L2 + L3 | — | 需理解全部分层约定 |
