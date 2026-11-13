# L1 入口层 — Controller、Filter、DTO

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-13：方案A重构——方法表下沉到 L2，L1 只保留 Controller/Filter 级别总览
> - 2026-06-01：Controller 统一使用 Result<T> 包装响应，DTO 表补充 Result

## Controller 总览

| Controller | 路径前缀 | 方法数 | 说明 | 详情 |
|------------|---------|-------|------|------|
| ApiKeyConfigController | /admin/apikey | 5 | API Key 管理 | → [L2-DOMAIN-APIKEY](L2-DOMAIN-APIKEY.md) |

## 全局过滤器

| Filter | Order | 职责 | 关键行为 |
|--------|-------|------|---------|
| RequestLogFilter | -200 | 请求日志 | 生成 TraceId → X-Trace-Id，记录请求耗时 |
| ApiRateLimiterFilter | -2 | 限流 | Redis Lua 令牌桶，超限返回 429 |
| ApiWebFilter | -1 | 鉴权 | X-API-Key 校验 → X-Caller-Id，失败返回 401/403 |

## DTO 速查

| DTO | 用途 | 源码路径 |
|-----|------|---------|
| Result\<T\> | 统一响应包装（code + msg + data），Controller 返回类型 | model/ |
| ApiKeyCreateRequest | 创建 API Key（callerName, status, rateLimit, ipWhitelist） | model/request/ |
| ApiKeyUpdateRequest | 更新 API Key（id必填，其余可选） | model/request/ |
| ApiKeyPageQueryRequest | 分页查询（pageNum, pageSize, keyword） | model/request/ |
| ApiKeyConfigResponse | API Key 响应（apiKey脱敏、callerId、callerName、rateLimit） | model/response/ |
| GatewayPageResponse\<T\> | 网关分页响应（total + list） | model/response/ |
