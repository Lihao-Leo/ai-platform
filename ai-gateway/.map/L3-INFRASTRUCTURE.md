# L3 基础设施层 — 存储、缓存、限流

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-06-01：Controller 引入 Result<T> 包装响应，移除"不引入 Result"约束

## 数据库

| 表名 | 实体 | 用途 |
|------|------|------|
| ews_ai_api_key_config | ApiKeyConfig | API Key 配置 |

| 项目 | 值 |
|------|------|
| 数据库 | ai_uat_db（127.0.0.1:3306） |
| 访问方式 | R2DBC（响应式，非 MyBatis） |

## 缓存

| Key/类型 | TTL | 用途 | 操作方 |
|----------|-----|------|--------|
| Redis: API Key 配置 | 10min | 鉴权时缓存 apiKey→callerId 映射 | ApiKeyService |
| Caffeine: 本地缓存 | 5min | 二级缓存，最大 1000 条 | ApiKeyService |

| 项目 | 值 |
|------|------|
| Redis模式 | Sentinel（mymaster，127.0.0.1:26382） |
| Redis客户端 | ReactiveRedisTemplate（禁止阻塞操作） |

## 限流

| 项目 | 值 |
|------|------|
| 算法 | Redis Lua 令牌桶（滑动窗口） |
| 默认容量 | 20 QPS |
| 桶 TTL | 30 分钟 |
| 脚本 | resources/scripts/rate_limiter.lua |

## 全局错误处理

| 项目 | 值 |
|------|------|
| 类 | GlobalErrorHandler |
| 响应格式 | HashMap + fastjson（网关异常兜底，Controller 正常响应使用 Result<T>） |
| 覆盖状态码 | 400, 401, 403, 404, 429, 500, 502 |

## 特殊约束

| 约束 | 原因 |
|------|------|
| 禁止 ThreadLocal | Reactive 环境，请求可能切换线程 |
| 禁止阻塞操作 | ReactiveRedisTemplate 替代 RedisTemplate |
| Controller 响应用 Result<T> | 统一响应包装（code + msg + data），异常兜底仍用 HashMap |
