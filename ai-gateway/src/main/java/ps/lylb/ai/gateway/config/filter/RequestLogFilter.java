package ps.lylb.ai.gateway.config.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import ps.lylb.ai.gateway.config.GatewayContext;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * 请求日志过滤器 — 生成 TraceId、记录入口/出口日志
 */
@Slf4j
@Component
public class RequestLogFilter implements GlobalFilter, Ordered {

    private static final String TRACE_ID_KEY = "X-Trace-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();

        // 生成 TraceId
        String traceId = UUID.randomUUID().toString().replace("-", "");
        exchange.getAttributes().put(TRACE_ID_KEY, traceId);

        // 写入 GatewayContext
        GatewayContext ctx = GatewayContext.from(exchange);
        ctx.setTraceId(traceId);
        ctx.setClientIp(getClientIp(request));

        // 将 traceId 写入请求头传递给下游
        ServerHttpRequest mutatedRequest = request.mutate()
                .header(TRACE_ID_KEY, traceId)
                .build();

        // 记录入口日志
        String apiKey = request.getHeaders().getFirst("X-API-Key");
        String maskedKey = maskApiKey(apiKey);
        log.info("[Gateway] 请求进入, path={}, clientIp={}, apiKey={}, traceId={}",
                path, ctx.getClientIp(), maskedKey, traceId);

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .then(Mono.fromRunnable(() -> {
                    ServerHttpResponse response = exchange.getResponse();
                    // 响应未提交时才写入响应头
                    if (!response.isCommitted()) {
                        response.getHeaders().add(TRACE_ID_KEY, traceId);
                    }
                    log.info("[Gateway] 请求完成, path={}, status={}, cost={}ms, traceId={}",
                            path, response.getStatusCode(), ctx.getElapsedMs(), traceId);
                }));
    }

    @Override
    public int getOrder() {
        return -200;
    }

    private String getClientIp(ServerHttpRequest request) {
        String ip = request.getHeaders().getFirst("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeaders().getFirst("X-Real-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddress() != null
                    ? request.getRemoteAddress().getAddress().getHostAddress()
                    : "unknown";
        }
        // X-Forwarded-For 可能包含多个 IP，取第一个
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }

    private String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) {
            return "none";
        }
        if (apiKey.length() <= 4) {
            return "****";
        }
        return apiKey.substring(0, 4) + "****";
    }
}
