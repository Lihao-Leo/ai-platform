package ps.lylb.ai.gateway.config.filter;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import ps.lylb.ai.gateway.config.GatewayContext;
import ps.lylb.ai.gateway.service.ApiKeyService;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * API鉴权过滤器 — X-API-Key 校验
 */
@Slf4j
@Component
public class ApiWebFilter implements GlobalFilter, Ordered {

    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String CALLER_ID_HEADER = "X-Caller-Id";

    @Resource
    private ApiKeyService apiKeyService;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();
        // 管理接口跳过鉴权
        if (path.startsWith("/admin/")) {
            return chain.filter(exchange);
        }
        String apiKey = request.getHeaders().getFirst(API_KEY_HEADER);
        // 缺少 API Key → 401
        if (apiKey == null || apiKey.isEmpty()) {
            log.warn("[Gateway] 缺少API Key, path={}", request.getPath().value());
            return writeErrorResponse(exchange, HttpStatus.UNAUTHORIZED, 401, "缺少API Key");
        }
        // 通过 ApiKeyService 查询（Redis → DB 缓存穿透保护）
        return apiKeyService.getCallerId(apiKey)
                .flatMap(callerId -> {
                    // 防止重复订阅导致 chain.filter 执行两次
                    if (exchange.getResponse().isCommitted()) {
                        return Mono.just(true);
                    }
                    // 命中 → 写入上下文 + 请求头 → 放行
                    GatewayContext ctx = GatewayContext.from(exchange);
                    ctx.setCallerId(callerId);

                    ServerHttpRequest mutatedRequest = request.mutate()
                            .header(CALLER_ID_HEADER, callerId)
                            .build();

                    log.debug("[Gateway] 鉴权通过, callerId={}, path={}", callerId, request.getPath().value());
                    return chain.filter(exchange.mutate().request(mutatedRequest).build())
                            .thenReturn(true)
                            .onErrorResume(e -> {
                                // 响应已提交（客户端已收到数据），忽略后续异常
                                if (exchange.getResponse().isCommitted()) {
                                    log.debug("[Gateway] 响应已提交，忽略异常: path={}", request.getPath().value());
                                    return Mono.just(true);
                                }
                                return Mono.error(e);
                            });
                })
                .switchIfEmpty(Mono.defer(() -> {
                    // 未命中 → 403
                    log.warn("[Gateway] 无效的API Key, path={}", request.getPath().value());
                    return writeErrorResponse(exchange, HttpStatus.FORBIDDEN, 403, "无效的API Key")
                            .thenReturn(false);
                }))
                .then();
    }

    @Override
    public int getOrder() {
        return -1;
    }

    private Mono<Void> writeErrorResponse(ServerWebExchange exchange, HttpStatus httpStatus,
                                           int code, String msg) {
        if (exchange.getResponse().isCommitted()) {
            log.warn("[Gateway] 响应已提交，无法写入错误响应, path={}", exchange.getRequest().getPath().value());
            return Mono.empty();
        }
        Map<String, Object> result = new HashMap<>();
        result.put("code", code);
        result.put("msg", msg);
        byte[] bytes = JSON.toJSONString(result).getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        exchange.getResponse().setStatusCode(httpStatus);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}
