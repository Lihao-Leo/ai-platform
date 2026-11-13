# 01 架构总览

## 🏗️ 系统全景

```
外部调用方 (Dify / B端Agent / C端Agent)
    ↓ HTTP + X-API-Key
ai-gateway (8080) ──鉴权/限流──→ Redis / Apollo
    ├── ↓ lb:// (路由转发)
    │   ai-open-server (公共 API)
    └── ↓ RewritePath /api/knowledge/** → /ai/knowledge/**
        ai-knowledge-server (9005)

ai-knowledge-server (9005) ──支持网关路由 + 直接访问──→
    ├── PowerJob 定时触发 → 读 MySQL(ews_ai_sync) → 调 Dify API 推文档
    └── 管理后台直接调用 CRUD 接口
```

> ⚠️ ai-gateway 可通过 RewritePath 路由到 ai-knowledge-server；knowledge-server 也可独立直接访问。

## 🔧 技术栈

### 核心框架

| 组件 | 版本 | 约束 |
|---|---|---|
| Java | 11 | 禁用 record、text blocks 等 14+ 特性 |
| Spring Boot | 2.6.6 | |
| Spring Cloud Gateway | ai-gateway 专用 | Reactive，禁止阻塞操作 |
| MyBatis-Plus | 3.5.2 | 分页用 `IPage` + `Page`，禁用 PageHelper |

### 中间件

| 组件 | 用途 | 约束 |
|---|---|---|
| MySQL | 主库 ews_ai_sync | |
| Redis | 限流 + 缓存 | |
| RocketMQ | 消息队列 | |

### 工具与配置

| 组件 | 用途 | 约束 |
|---|---|---|
| Apollo | 配置中心 | 禁用 Nacos |
| PowerJob | 定时任务 | knowledge-server 数据同步触发 |
| Jasypt | 配置加密 | 算法：`PBEWITHHMACSHA512ANDAES_256` |
| JWT | com.auth0:java-jwt:3.17.0 | gateway 认证 |

## 📋 服务速查

| | ai-gateway | ai-knowledge-server |
|---|---|---|
| 端口 | 8080 | 9005 |
| 编程模型 | Reactive | 传统 Servlet |
| context-path | / | /ai/knowledge |
| 数据库 | R2DBC(读 api_key 表) | MySQL(ews_ai_sync) |
| 外部依赖 | Redis / Apollo | MySQL / Dify API / PowerJob |
| 路由目标 | ai-open-server / ai-knowledge-server | 无 |

## 📦 模块结构

### ai-knowledge-server（8 模块）

```
ps.lylb.ai.knowledge
├── web/            # 启动类 + Controller + GlobalExceptionHandler
├── biz/            # 业务编排层
├── service/        # 核心业务逻辑（接口 + impl）
├── model/          # DTO + 基类（BaseDO / BasePageRequest / Request / Response）
├── dal/            # 数据访问（DO / Mapper / XML）
├── integration/    # 外部调用（DifyKnowledgeClient）
├── facade/         # 对外接口定义（预留，当前未使用）
└── util/           # 工具类（Result / BusinessException / PageResponse）
```

### ai-gateway（单模块）

```
ps.lylb.ai.gateway
├── AiGatewayApplication.java
├── config/
│   ├── filter/      # RequestLogFilter(-200) / ApiRateLimiterFilter(-2) / ApiWebFilter(-1)
│   ├── GatewayContext.java
│   ├── RedisConfig.java
│   └── CaffeineCacheConfig.java
├── controller/      # ApiKeyConfigController
├── error/           # GlobalErrorHandler
├── model/
│   ├── entity/      # ApiKeyConfig
│   ├── request/     # CreateRequest / UpdateRequest / PageQueryRequest
│   └── response/    # ApiKeyConfigResponse / GatewayPageResponse
├── repository/      # ApiKeyConfigRepository（R2DBC）
└── service/         # ApiKeyService + ApiKeyConfigService
```

## 🔗 分层调用链

**knowledge-server（严格单向，禁止跨层）：**
```
Controller → Biz → Service → Mapper
Controller → integration（外部调用）
model / util 被所有层引用
```

**gateway（Filter 链顺序）：**
```
RequestLogFilter(order=-200) → ApiRateLimiterFilter(order=-2) → ApiWebFilter(order=-1) → 路由 → 转发
```
