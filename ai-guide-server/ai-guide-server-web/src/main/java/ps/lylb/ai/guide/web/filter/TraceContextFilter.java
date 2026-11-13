package ps.lylb.ai.guide.web.filter;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;
import ps.lylb.ai.guide.biz.trace.TraceContext;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

/**
 * 链路上下文过滤器
 * 消费 ai-gateway 注入的 X-Trace-Id / X-Caller-Id 头（本服务不做 API-Key 校验，信任内网网关）；
 * 无 traceId 时本地生成（支持绕网关直连冒烟）。
 */
@Slf4j
public class TraceContextFilter extends OncePerRequestFilter implements Ordered {

    public static final String TRACE_HEADER = "X-Trace-Id";
    public static final String CALLER_HEADER = "X-Caller-Id";
    private static final String MDC_TRACE_ID = "traceId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String traceId = request.getHeader(TRACE_HEADER);
            if (traceId == null || traceId.isEmpty()) {
                traceId = UUID.randomUUID().toString().replace("-", "");
            }
            String callerId = request.getHeader(CALLER_HEADER);
            MDC.put(MDC_TRACE_ID, traceId);
            TraceContext.init(traceId, callerId);
            response.setHeader(TRACE_HEADER, traceId);
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_TRACE_ID);
            TraceContext.clear();
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
