package ps.lylb.ai.api.server.web.log;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

/**
 * BaseAop
 * @author songdewei@01lb.com.cn
 * @date 2022-06-02 Time: 16:31:11
 */
@Slf4j
public abstract class BaseLog {

    public final long SLOW_MS = 300L;

    /**
     * 标准驼峰格式
     */
    private final static ObjectMapper MAPPER = new JacksonBuilder().
            setSerializationInclusion(JsonInclude.Include.NON_NULL).
            configure(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT, true).
            build();

    /**
     * 将对象转换成json字符串。
     *
     * @param obj 元对象数据
     * @return json字符串
     */
    protected String objectToJson(Object obj) {
        try {
            return MAPPER.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            log.error("JacksonUtils.objectToJson,ex:", e);
            return null;
        }
    }

    protected String getArgs(Object[] args) {
        try {
            return objectToJson(args);
        } catch (Exception e) {
            return null;
        }
    }
}
