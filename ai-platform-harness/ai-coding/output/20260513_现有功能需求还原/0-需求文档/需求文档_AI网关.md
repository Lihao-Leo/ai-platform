# 需求文档：AI 网关

## 1. 需求背景

AI 平台对外提供统一 API 入口，需要一套鉴权、限流和路由机制，确保只有持有合法 API Key 的调用方才能访问下游服务，并对请求频率进行限制，同时将请求路由到正确的内部服务。

## 2. 功能描述

### 2.1 API Key 管理
- 管理后台可创建、更新、删除、分页查询 API Key 配置
- 创建时自动生成 32 位 API Key（`ak-` 前缀）和唯一 Caller ID（`caller_` 前缀）
- 每个 API Key 关联调用方名称、限流配置、IP 白名单、启用状态

### 2.2 请求鉴权
- 所有请求必须携带 `X-API-Key` 请求头
- 网关校验 API Key 合法性，合法请求注入 `X-Caller-Id` 头后转发
- 非法请求返回 401（Key 缺失或格式错误）或 403（Key 不存在或已禁用）

### 2.3 限流控制
- 基于令牌桶算法对每个 Caller 独立限流
- 超出限流阈值的请求返回 429
- 限流参数可在 API Key 配置中独立设置

### 2.4 路由转发
- `/api/server/**` → 转发至 ai-open-server（剥离 `/api/server` 前缀）
- `/api/knowledge/**` → 重写路径后转发至 ai-knowledge-server
- 路由规则通过 Apollo 配置中心动态管理，无需重启

### 2.5 请求追踪
- 每个请求自动生成 TraceId（`X-Trace-Id` 响应头）
- 记录请求方法、路径、耗时

### 用户角色
- **管理员**：管理 API Key 配置、路由规则
- **服务调用方**：通过 API Key 调用下游服务（Dify Agent / B端 Agent / C端 Agent）

## 3. 业务规则

### 鉴权规则
- 如果请求未携带 `X-API-Key` 头，则返回 401："Missing API Key"
- 如果 API Key 格式不正确（非 `ak-` 前缀），则返回 401："Invalid API Key format"
- 如果 API Key 不存在或已禁用，则返回 403："Forbidden"
- 如果校验通过，则在请求头注入 `X-Caller-Id`

### 限流规则
- 如果 Caller 的限流配置为 null 或 0，则不限流
- 如果超出限流阈值，则返回 429，包含 `Retry-After` 信息
- 限流基于 Redis Lua 脚本实现，令牌桶 TTL 30 分钟

### IP 白名单规则
- 如果 API Key 配置了 IP 白名单，则只允许白名单内的 IP 访问
- 如果 IP 白名单为空，则不限制来源 IP

### 缓存规则
- API Key 校验结果缓存至 Redis（TTL 10 分钟）+ Caffeine 本地缓存（TTL 5 分钟，最大 1000 条）
- API Key 变更（创建/更新/删除）时自动清除缓存
- 缓存未命中时使用 SingleFlight 防止穿透

### 路由规则
- 如果请求路径不匹配任何路由规则，则返回 404
- 如果下游服务不可用，则返回 503，不暴露内部错误信息
- 如果下游服务超时，则返回 504

### 请求处理链（按 Order 排序）
1. RequestLogFilter（Order = -200）：生成 TraceId，记录请求日志
2. ApiRateLimiterFilter（Order = -2）：执行限流检查
3. ApiWebFilter（Order = -1）：执行 API Key 鉴权

### Reactive 约束
- 禁止使用 ThreadLocal（使用 GatewayContext 替代）
- 禁止阻塞操作（数据库访问使用 R2DBC）
- 错误响应用 HashMap + fastjson 序列化

## 4. 验收标准

- 能够创建 API Key，返回值包含脱敏后的 Key 信息
- 能够更新 API Key 的限流配置、IP 白名单、启用状态，更新后缓存立即失效
- 能够删除 API Key，删除后该 Key 立即无法通过鉴权
- 能够分页查询 API Key 列表，支持按关键词模糊搜索
- 携带合法 API Key 的请求能正常转发，响应头包含 `X-Trace-Id`
- 未携带 API Key 的请求返回 401
- 携带无效 API Key 的请求返回 403
- 超出限流阈值的请求返回 429
- 配置了 IP 白名单的 API Key，非白名单 IP 访问时返回 403
- `/api/knowledge/**` 请求能正确重写路径并转发到 ai-knowledge-server
- 路由规则变更后无需重启即可生效

## 5. 非功能要求

### 性能
- 鉴权 + 限流链路 P99 ≤ 10ms（命中缓存场景）
- 路由转发额外延迟 ≤ 5ms（不含下游响应时间）
- 本地缓存命中率 ≥ 90%（稳定流量场景）

### 安全
- API Key 创建后只展示一次完整值，后续查询返回脱敏值
- 不在日志中记录完整 API Key
- 限流 Lua 脚本原子操作，防止并发漏洞

### 可用性
- Redis 不可用时降级为本地 Caffeine 缓存
- 下游服务不可用时不影响网关自身稳定性
