# ai-gateway 项目总览

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-06-01：路由从 lb://（Feign/Nacos）迁移为 K8s DNS，移除 Feign 依赖，新增 Result 响应包装

## 技术栈

| 类型 | 技术 | 版本 |
|------|------|------|
| 语言 | Java | 11 |
| 框架 | Spring Cloud Gateway | (Spring Cloud 2021.0.1) |
| 数据库 | MySQL + R2DBC | 响应式访问 |
| 缓存 | Redis (ReactiveRedisTemplate) | Sentinel 模式 |
| 本地缓存 | Caffeine | TTL 5min，最大 1000 |
| 服务发现 | K8s DNS | 替代原 Nacos/Feign 方案 |
| 配置中心 | Apollo | 1.9.1 |
| 监控 | Actuator + Micrometer (Prometheus) | — |
| JWT | Auth0 Java JWT | 3.17.0 |
| 加密 | Jasypt | PBEWithMD5AndDES |
| JSON | Fastjson | 1.2.83 |
| 简化代码 | Lombok | (父POM管理) |

## 服务形态

Harness 网关服务 — Reactive 环境，无传统分层（Controller + Filter + Service + Repository）

## 服务信息

| 项目 | 值 |
|------|------|
| 服务端口 | 8080 |
| 应用名 | ai-gateway |
| Profile | testnew + gateway |

## 业务能力

1 个 Controller（5 个接口），详见 → [L1-ENTRY.md](L1-ENTRY.md)

## 请求处理链

```
HTTP 请求
  → RequestLogFilter(-200)   生成 TraceId，记录请求日志
  → ApiRateLimiterFilter(-2) Redis Lua 令牌桶限流
  → ApiWebFilter(-1)         X-API-Key 校验，写 X-Caller-Id
  → Gateway 路由转发          StripPrefix + RewritePath
  → 下游服务响应 / GlobalErrorHandler 兜底
```

## 路由规则

| 路径前缀 | 目标服务 | URI 模式 | 处理 |
|---------|---------|---------|------|
| `/api/server/**` | ai-open-server | `${app.route.ai-open-server:http://ai-open-server}` | StripPrefix |
| `/api/knowledge/**` | ai-knowledge-server | `${app.route.ai-knowledge-server:http://ai-knowledge-server}` | RewritePath（去掉 /api/knowledge） |

> 路由使用 K8s DNS 服务发现，可通过 `app.route.*` 配置覆盖

## 外部依赖

| 依赖 | 用途 |
|------|------|
| MySQL (ai_uat_db, R2DBC) | API Key 配置存储 |
| Redis (Sentinel) | 限流（Lua 令牌桶）、API Key 缓存（TTL 10min） |
| Caffeine | 本地缓存（TTL 5min） |
| ai-knowledge-server | 下游路由目标（K8s DNS） |
| ai-open-server | 下游路由目标（K8s DNS） |

## 模块结构

```
ai-gateway/src/main/java/ps/lylb/ai/gateway/
├── config/
│   ├── filter/              # 全局过滤器（3个）
│   │   ├── RequestLogFilter     TraceId + 请求日志
│   │   ├── ApiWebFilter         API Key 鉴权
│   │   └── ApiRateLimiterFilter 令牌桶限流
│   ├── GatewayContext.java  # 请求上下文（Reactive，禁止 ThreadLocal）
│   ├── RedisConfig.java     # ReactiveRedis + Lua 脚本
│   └── CaffeineCacheConfig.java
├── controller/
│   └── ApiKeyConfigController  # API Key 管理接口
├── error/
│   └── GlobalErrorHandler   # 全局异常（HashMap + fastjson）
├── model/
│   ├── Result.java          # 统一响应包装（code + msg + data）
│   ├── entity/              # 数据实体
│   ├── request/             # 请求 DTO
│   └── response/            # 响应 VO
├── repository/
│   └── ApiKeyConfigRepository  # R2DBC 数据访问
└── service/
    ├── ApiKeyService        # API Key 校验（Redis 缓存 + SingleFlight）
    └── ApiKeyConfigService  # API Key CRUD + 缓存失效
```

## 加载规则

| 任务类型 | 必读层 | 按需加载层 | 原因 |
|---------|-------|----------|------|
| 新增路由/修改路由 | L0 | application-gateway.yml | 路由配置在 yml 中 |
| Filter 修改 | L0 + L1 | — | 需理解过滤器顺序和链路 |
| API Key 管理 | L0 + L1 | — | Controller + Service 完整链路 |
| 限流相关 | L0 + L3 | L1（看 Filter） | 需理解 Redis Lua + 配置 |
| Bug 排查 | L0 + L1 | 根据链路深入 | 先定位入口 |
