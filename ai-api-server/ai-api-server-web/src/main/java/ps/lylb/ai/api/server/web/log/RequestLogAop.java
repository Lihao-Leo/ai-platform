package ps.lylb.ai.api.server.web.log;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import ps.lylb.ai.api.server.web.exception.BusinessException;

import java.util.concurrent.RejectedExecutionException;

/**
 * RequestLogAop Controller 接口请求日志aop
 *
 * @author songdewei@01lb.com.cn
 * @date 2022-06-02 Time: 16:31:11
 */
@Slf4j
@Aspect
@Component
public class RequestLogAop extends BaseAop {

    @Pointcut("execution(* ps.lylb.ai.api.server.biz.facade.*.*(..))")
    public void methodCallPointcut() {
    }

    @Around("methodCallPointcut()")
    public Object around(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {
        var start = System.currentTimeMillis();
        Object obj = null;
        String methodUri = null;
        String uri = null;
        String params = null;
        try {
            var request = getHttpRequest();
            methodUri = request.getMethod();
            uri = request.getRequestURI();
            params = this.objectToJson(proceedingJoinPoint.getArgs());
            obj = proceedingJoinPoint.proceed();
        } catch (RejectedExecutionException e) {
            log.error("RejectedExecutionException e:", e);
            throw new BusinessException(HttpStatus.BAD_REQUEST, "服务高峰期，请稍后再试!");
        } catch (Exception e) {
            log.error("RequestLogAop_ex_log, \r\n【req】= {},method:{},params:{},\r\n【ex】:{}", uri, methodUri, params, e.getMessage());
            throw e;
        } finally {
            long cost = System.currentTimeMillis() - start;
            if (cost > SLOW_MS) {
                log.info("RequestLogAop_rep_slowly, \r\n【req】= {},method:{},params:{},\r\n【rep】:{},\r\n【cost】:{},\r\n【user】:{}", uri, methodUri, params, objectToJson(obj), cost);
            } else {
                log.info("RequestLogAop_rep, \r\n【req】= {},method:{},params:{},\r\n【rep】:{},\r\n【cost】:{},\r\n【user】:{}", uri, methodUri, params, objectToJson(obj), cost);
            }
        }
        return obj;
    }
}
