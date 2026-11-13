package ps.lylb.ai.guide.web.log;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.util.JsonUtil;

/**
 * 接口出入参日志切面（慢日志阈值 300ms）
 * 覆盖 web.controller 包全部接口
 */
@Slf4j
@Aspect
@Component
public class RequestLogAop {

    private static final long SLOW_MS = 300;

    @Around("execution(* ps.lylb.ai.guide.web.controller..*.*(..))")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        long begin = System.currentTimeMillis();
        String method = joinPoint.getSignature().toShortString();
        String argsSummary = summarize(joinPoint.getArgs());
        try {
            Object result = joinPoint.proceed();
            long cost = System.currentTimeMillis() - begin;
            if (cost > SLOW_MS) {
                log.warn("API_SLOW method={} cost={}ms args={}", method, cost, argsSummary);
            } else {
                log.info("API method={} cost={}ms args={}", method, cost, argsSummary);
            }
            return result;
        } catch (Throwable e) {
            long cost = System.currentTimeMillis() - begin;
            log.error("API_ERROR method={} cost={}ms args={} err={}", method, cost, argsSummary, e.getMessage());
            throw e;
        }
    }

    /**
     * 参数摘要：messageId/sessionId 等关键标识为主，避免大对象全量打印
     */
    private String summarize(Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Object arg : args) {
            if (arg == null) {
                continue;
            }
            String json;
            try {
                json = JsonUtil.mapper().writeValueAsString(arg);
            } catch (Exception e) {
                json = String.valueOf(arg);
            }
            if (json.length() > 300) {
                json = json.substring(0, 300) + "...";
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(json);
        }
        return sb.toString();
    }
}
