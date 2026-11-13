package ps.lylb.ai.api.server.web.log;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;

/**
 * BaseAop
 * @author songdewei@01lb.com.cn
 * @date 2022-06-02 Time: 16:31:11
 */
@Slf4j
public abstract class BaseAop extends BaseLog {

    protected HttpServletRequest getHttpRequest() {
        ServletRequestAttributes requestAttributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (null == requestAttributes) {
            return null;
        }
        return requestAttributes.getRequest();
    }
}
