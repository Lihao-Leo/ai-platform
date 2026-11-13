package ps.lylb.ai.gateway.config.filter;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import ps.lylb.ai.gateway.service.ApiKeyService;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * API限流过滤器 — Redis Lua 令牌桶
 */
@Slf4j
@Component
public class ApiRateLimiterFilter implements GlobalFilter, Ordered {

    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String RATE_LIMIT_KEY_PREFIX = "ai:gateway:ratelimit:";

    /** 桶容量，默认 20，可通过 Apollo 动态配置 */
    @org.springframework.beans.factory.annotation.Value("${gateway.ratelimit.capacity:20}")
    private int capacity;

    /** 每秒补充令牌数，默认 20 */
    @org.springframework.beans.factory.annotation.Value("${gateway.ratelimit.rate:20}")
    private int rate;

    @Resource
    private ApiKeyService apiKeyService;

    @Resource
    private ReactiveRedisTemplate<String, String> reactiveRedisTemplate;

    @Resource
    private DefaultRedisScript<Long> rateLimiterScript;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().value();

        // 管理接口跳过限流
        if (path.startsWith("/admin/")) {
            return chain.filter(exchange);
        }

        String apiKey = exchange.getRequest().getHeaders().getFirst(API_KEY_HEADER);
        if (apiKey == null || apiKey.isEmpty()) {
            // 无 API Key，放行给 ApiWebFilter 处理 401
            return chain.filter(exchange);
        }

        // 通过 ApiKeyService 获取 callerId（Redis → DB 缓存穿透保护）
        return apiKeyService.getCallerId(apiKey)
                .flatMap(callerId -> doRateLimit(exchange, chain, callerId))
                .switchIfEmpty(Mono.defer(() -> {
                    // callerId 为空，放行给 ApiWebFilter 处理 403
                    return chain.filter(exchange).thenReturn(true);
                }))
                .then();
    }

    private Mono<Boolean> doRateLimit(ServerWebExchange exchange, GatewayFilterChain chain, String callerId) {
        String rateLimitKey = RATE_LIMIT_KEY_PREFIX + callerId;
        long nowMs = System.currentTimeMillis();

        return reactiveRedisTemplate.execute(
                rateLimiterScript,
                Collections.singletonList(rateLimitKey),
                Arrays.asList(
                        String.valueOf(capacity),
                        String.valueOf(rate),
                        String.valueOf(nowMs),
                        "1"
                )
        ).next()
                .flatMap(result -> {
                    if (result != null && result == 1L) {
                        return chain.filter(exchange).thenReturn(true);
                    } else {
                        log.warn("[Gateway] 请求被限流, callerId={}, path={}",
                                callerId, exchange.getRequest().getPath().value());
                        return writeRateLimitResponse(exchange).thenReturn(false);
                    }
                });
    }

    @Override
    public int getOrder() {
        return -2;
    }

    private Mono<Void> writeRateLimitResponse(ServerWebExchange exchange) {
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("msg", "请求过于频繁");

        byte[] bytes = JSON.toJSONString(result).getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);

        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
