# AI 开发任务单

## 📋 基本信息
- **需求名称**：AI Gateway 鉴权与限流
- **需求日期**：2026-04-30
- **目标服务**：☑ ai-gateway　　☐ ai-knowledge-server
- **关联技术方案**：`docs/技术方案_知识库同步.md`

## 🎯 本次需要实现的功能
1. RequestLogFilter（order=-200）：记录请求入口日志（请求路径、X-API-Key、来源IP、耗时），响应日志（状态码）
2. ApiRateLimiterFilter（order=-2）：基于 Redis Lua 令牌桶实现按 callerId 分级限流（Dify 100 QPS / B端 50 / C端 200 / 默认 20）
3. ApiWebFilter（order=-1）：X-API-Key 鉴权，通过 ApiKeyService 查询 apiKey → callerId 映射（Redis 缓存 → R2DBC DB 缓存穿透保护）
4. ApiKeyService：缓存穿透保护（Redis → R2DBC DB），单飞防并发，TTL 10min
5. 路由配置：`lb://ai-open-server` 路由 + `ai-knowledge-server` 路由（RewritePath）
6. GlobalErrorHandler：统一错误响应格式（JSON），使用 HTTP 状态码 int + HashMap + fastjson

## 📦 需要新增/修改的文件

### knowledge-server
| 层 | 文件 | 新增/修改 |
|---|---|---|
| Controller | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Biz | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Service | | ☐ 新增　☐ 修改　☑ 不涉及 |
| DTO / Request / Response | | ☐ 新增　☐ 修改　☑ 不涉及 |
| DO | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Mapper + XML | | ☐ 新增　☐ 修改　☑ 不涉及 |
| integration | | ☐ 新增　☐ 修改　☑ 不涉及 |

### ai-gateway
| 类型 | 文件 | 新增/修改 |
|---|---|---|
| Filter | config/filter/RequestLogFilter.java | ☑ 新增　☐ 修改 |
| Filter | config/filter/ApiRateLimiterFilter.java | ☑ 新增　☐ 修改 |
| Filter | config/filter/ApiWebFilter.java | ☑ 新增　☐ 修改 |
| Service | service/ApiKeyService.java | ☑ 新增　☐ 修改 |
| Config | config/GatewayContext.java | ☑ 新增　☐ 修改 |
| Config | application-gateway.yml | ☐ 新增　☑ 修改 |
| Error | error/GlobalErrorHandler.java | ☑ 新增　☐ 修改 |
| Model | model/Result.java | ☑ 新增　☐ 修改 |
| Lua | resources/scripts/rate_limiter.lua | ☑ 新增　☐ 修改 |

### 数据库
- [ ] 新增 DDL
- [ ] 修改表结构
- [☑] 不涉及

## 🔗 调用层级图

```
外部请求 (HTTP + X-API-Key)
    │
    ▼
┌─ RequestLogFilter (order=-200) ──────────────────────────┐
│  记录：请求路径 / 来源IP / X-API-Key前4位 / 时间戳        │
└──────────────────────────────────────────────────────────┘
    │
    ▼
┌─ ApiRateLimiterFilter (order=-2) ────────────────────────┐
│  1. 从 Header 取 X-API-Key                               │
│  2. 查 Redis: ai:gateway:apikey:{apiKey} → callerId      │
│  3. 按 callerId 查 Apollo 配置获取限流阈值                │
│  4. 执行 Lua 令牌桶: ai:gateway:ratelimit:{callerId}      │
│  5. 允许 → chain.filter() / 拒绝 → 返回 429              │
└──────────────────────────────────────────────────────────┘
    │
    ▼
┌─ ApiWebFilter (order=-1) ────────────────────────────────┐
│  1. 从 Header 取 X-API-Key                               │
│  2. 查 Redis: ai:gateway:apikey:{apiKey} → callerId      │
│     ├── 命中 → 写入 GatewayContext                        │
│     └── 未命中 → 返回 403 "无效的API Key"                 │
│  3. 无 X-API-Key Header → 返回 401 "缺少API Key"         │
└──────────────────────────────────────────────────────────┘
    │
    ▼
┌─ Spring Cloud Gateway Route ─────────────────────────────┐
│  Path=/api/server/**  → lb://ai-open-server              │
│  Path=/api/knowledge/** → http://localhost:9005           │
│    RewritePath=/api/knowledge/** → /ai/knowledge/**      │
└──────────────────────────────────────────────────────────┘
    │
    ▼
┌─ GlobalErrorHandler（异常兜底）──────────────────────────┐
│  400 → {"code":400,"msg":"请求参数错误"}                 │
│  401 → {"code":401,"msg":"认证失败"}                      │
│  403 → {"code":403,"msg":"无访问权限"}                    │
│  429 → {"code":429,"msg":"请求过于频繁"}                  │
│  500 → {"code":500,"msg":"服务异常"}                      │
└──────────────────────────────────────────────────────────┘
```

## 📝 核心伪代码

### RequestLogFilter

```java
@Component @Slf4j
public class RequestLogFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startTime = System.currentTimeMillis();
        String path = exchange.getRequest().getPath().value();
        String apiKey = exchange.getRequest().getHeaders().getFirst("X-API-Key");
        String clientIp = exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();

        // 脱敏：只记录 API Key 前4位
        String maskedKey = StringUtils.isNotBlank(apiKey) ? apiKey.substring(0, 4) + "***" : "N/A";
        log.info("[Gateway] 请求进入 path={}, clientIp={}, apiKey={}", path, clientIp, maskedKey);

        return chain.filter(exchange).then(Mono.fromRunnable(() -> {
            long cost = System.currentTimeMillis() - startTime;
            int status = exchange.getResponse().getStatusCode().value();
            log.info("[Gateway] 请求完成 path={}, status={}, cost={}ms", path, status, cost);
        }));
    }

    @Override
    public int getOrder() { return -200; }
}
```

### ApiRateLimiterFilter

```java
@Component @Slf4j
public class ApiRateLimiterFilter implements GlobalFilter, Ordered {
    @Resource
    private ReactiveRedisTemplate<String, String> reactiveRedisTemplate;
    @Resource
    private DefaultRedisScript<Long> rateLimiterScript;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String apiKey = exchange.getRequest().getHeaders().getFirst("X-API-Key");
        if (StringUtils.isBlank(apiKey)) {
            // 无 Key，交给 ApiWebFilter 处理 401
            return chain.filter(exchange);
        }

        return getCallerId(apiKey)
            .flatMap(callerId -> {
                if (callerId == null) {
                    // Key 无效，交给 ApiWebFilter 处理 403
                    return chain.filter(exchange);
                }
                // 从 Apollo 获取该 callerId 的限流阈值（Dify:100 / B端:50 / C端:200 / 默认:20）
                int rateLimit = getRateLimitFromApollo(callerId);
                return tryAcquire(callerId, rateLimit)
                    .flatMap(allowed -> {
                        if (allowed) {
                            return chain.filter(exchange);
                        }
                        log.warn("[Gateway] 限流触发 callerId={}", callerId);
                        return writeErrorResponse(exchange, HttpStatus.TOO_MANY_REQUESTS, 429, "请求过于频繁");
                    });
            });
    }

    /** 执行 Lua 令牌桶 */
    private Mono<Boolean> tryAcquire(String callerId, int rateLimit) {
        String key = "ai:gateway:ratelimit:" + callerId;
        // Lua 参数：key, 令牌桶容量=rateLimit, 补充速率=rateLimit, 当前时间戳, 申请令牌数=1
        return reactiveRedisTemplate.execute(rateLimiterScript,
                Collections.singletonList(key),
                String.valueOf(rateLimit), String.valueOf(rateLimit),
                String.valueOf(System.currentTimeMillis()), "1")
            .next()
            .map(result -> result == 1L);
    }

    @Override
    public int getOrder() { return -2; }
}
```

### rate_limiter.lua（令牌桶）

```lua
-- KEYS[1] = ai:gateway:ratelimit:{callerId}
-- ARGV[1] = 令牌桶容量 (rateLimit)
-- ARGV[2] = 补充速率 (rateLimit 个/秒)
-- ARGV[3] = 当前时间戳（毫秒）
-- ARGV[4] = 申请令牌数 (1)
-- 返回: 1=允许  0=拒绝

local key       = KEYS[1]
local capacity  = tonumber(ARGV[1])
local rate      = tonumber(ARGV[2])
local now       = tonumber(ARGV[3])
local requested = tonumber(ARGV[4])

-- 令牌桶窗口 1 秒
local window = 1000

-- 获取当前令牌数
local tokens = tonumber(redis.call('get', key) or capacity)

-- 计算应补充的令牌
local elapsed = 0
local lastRefill = tonumber(redis.call('get', key .. ':ts') or now)
elapsed = now - lastRefill
local refill = math.floor(elapsed / window) * rate

tokens = math.min(capacity, tokens + refill)

-- 消费令牌
if tokens >= requested then
    tokens = tokens - requested
    redis.call('set', key, tokens)
    redis.call('set', key .. ':ts', now)
    redis.call('expire', key, 30 * 60)       -- TTL 30 分钟
    redis.call('expire', key .. ':ts', 30 * 60)
    return 1
else
    redis.call('expire', key, 30 * 60)
    redis.call('expire', key .. ':ts', 30 * 60)
    return 0
end
```

### ApiWebFilter

```java
@Component @Slf4j
public class ApiWebFilter implements GlobalFilter, Ordered {
    @Resource
    private ApiKeyService apiKeyService;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String apiKey = exchange.getRequest().getHeaders().getFirst("X-API-Key");

        // 1. 缺少 API Key → 401
        if (StringUtils.isBlank(apiKey)) {
            log.warn("[Gateway] 缺少 X-API-Key, path={}", exchange.getRequest().getPath());
            return writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, 401, "缺少API Key");
        }

        // 2. 通过 ApiKeyService 查询（Redis → DB 缓存穿透保护）
        return apiKeyService.getCallerId(apiKey)
            .flatMap(callerId -> {
                // 命中 → 写入上下文 + 请求头 → 放行
                GatewayContext ctx = GatewayContext.from(exchange);
                ctx.setCallerId(callerId);
                ServerHttpRequest mutatedRequest = request.mutate()
                    .header("X-Caller-Id", callerId).build();
                return chain.filter(exchange.mutate().request(mutatedRequest).build())
                    .thenReturn(true);
            })
            .switchIfEmpty(Mono.defer(() -> {
                // 未命中 → 403
                log.warn("[Gateway] 无效 API Key, path={}", exchange.getRequest().getPath());
                return writeErrorResponse(exchange, HttpStatus.FORBIDDEN, 403, "无效的API Key")
                    .thenReturn(false);
            }))
            .then();
    }

    @Override
    public int getOrder() { return -1; }
}
```

### GlobalErrorHandler

```java
@Component @Slf4j
public class GlobalErrorHandler implements ErrorWebExceptionHandler {
    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.empty();
        }
        HttpStatus httpStatus = resolveHttpStatus(ex);
        String msg = resolveMessage(httpStatus);

        // 使用 HashMap + fastjson（Gateway 专用）
        Map<String, Object> result = new HashMap<>();
        result.put("code", httpStatus.value());   // HTTP 状态码 int
        result.put("msg", msg);

        byte[] bytes = JSON.toJSONString(result).getBytes(StandardCharsets.UTF_8);
        exchange.getResponse().setStatusCode(httpStatus);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return exchange.getResponse().writeWith(
            Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
    }
}
```

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 技术规约 → `.ai-harness/04_tech_std.md`
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）
- [ ] Filter 链顺序正确（-200 / -2 / -1）
- [ ] X-API-Key 鉴权：无 Key 返回 401，无效 Key 返回 403
- [ ] 限流：超限返回 HTTP 429 + `{"code":429,"msg":"请求过于频繁"}`
- [ ] 日志输出（@Slf4j 占位符，不拼接字符串，不记录 API Key 原文）
- [ ] Reactive 模型：无 ThreadLocal / 无阻塞操作
- [ ] Redis Key 设置 TTL，不超过 30 分钟
- [ ] 错误响应使用 fastjson（Gateway 专用），不使用 Jackson
- [ ] 敏感信息不暴露（不记录密码/Token/API Key 原文）
- [ ] 无魔法值（限流阈值用 Apollo 配置，不硬编码）
- [ ] Harness 代码未修改
