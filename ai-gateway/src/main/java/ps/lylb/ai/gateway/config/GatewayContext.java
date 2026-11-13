package ps.lylb.ai.gateway.config;

import lombok.Data;
import org.springframework.web.server.ServerWebExchange;

/**
 * 网关上下文工具
 * 在 Filter 链中传递请求级数据（如 userId、appId 等）
 */
@Data
public class GatewayContext {

    private static final String CONTEXT_KEY = "gatewayContext";

    private String userId;
    private String appId;
    private String clientIp;
    private String callerId;
    private String traceId;
    private long startTime;

    public static GatewayContext from(ServerWebExchange exchange) {
        GatewayContext ctx = (GatewayContext) exchange.getAttributes().get(CONTEXT_KEY);
        if (ctx == null) {
            ctx = new GatewayContext();
            ctx.setStartTime(System.currentTimeMillis());
            exchange.getAttributes().put(CONTEXT_KEY, ctx);
        }
        return ctx;
    }

    public long getElapsedMs() {
        return System.currentTimeMillis() - startTime;
    }
}
