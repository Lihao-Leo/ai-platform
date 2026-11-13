package ps.lylb.ai.gateway.error;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 全局异常处理器 — 完整 HTTP 状态码映射
 */
@Slf4j
@Component
@Order(-1)
public class GlobalErrorHandler implements ErrorWebExceptionHandler {

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            log.warn("[Gateway] 响应已提交，无法处理异常, path={}", exchange.getRequest().getPath().value());
            return Mono.empty();
        }
        HttpStatus httpStatus = resolveHttpStatus(ex);
        String msg = resolveMessage(httpStatus);
        // 500 级别才 log.error（含堆栈），其余 log.warn
        if (httpStatus.is5xxServerError()) {
            log.error("[Gateway] 服务异常, path={}, status={}, msg={}",
                    exchange.getRequest().getPath().value(), httpStatus.value(), ex.getMessage(), ex);
        } else {
            log.warn("[Gateway] 请求异常, path={}, status={}, msg={}",
                    exchange.getRequest().getPath().value(), httpStatus.value(), ex.getMessage());
        }
        Map<String, Object> result = new HashMap<>();
        result.put("code", httpStatus.value());
        result.put("msg", msg);
        byte[] bytes = JSON.toJSONString(result).getBytes(StandardCharsets.UTF_8);
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        exchange.getResponse().setStatusCode(httpStatus);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private HttpStatus resolveHttpStatus(Throwable ex) {
        if (ex instanceof ResponseStatusException) {
            return ((ResponseStatusException) ex).getStatus();
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private String resolveMessage(HttpStatus status) {
        switch (status) {
            case BAD_REQUEST:
                return "请求参数错误";
            case UNAUTHORIZED:
                return "认证失败";
            case FORBIDDEN:
                return "无访问权限";
            case NOT_FOUND:
                return "请求路径不存在";
            case TOO_MANY_REQUESTS:
                return "请求过于频繁";
            case GATEWAY_TIMEOUT:
                return "下游超时或无法连接";
            default:
                return "服务异常";
        }
    }
}
