package ps.lylb.ai.api.server.web.log;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

import java.text.SimpleDateFormat;
import java.util.TimeZone;


/**
 * JacksonBuilder 定制 ObjectMapper
 * @author songdewei@01lb.com.cn
 * @date 2022-06-09 Time: 16:31:11
 */
public class JacksonBuilder {

    private ObjectMapper objectMapper;

    public JacksonBuilder(){
        objectMapper = new ObjectMapper();
    }

    /**
     *
     通过该方法对 mapper 对象进行设置，所有序列化的对象都将按改规则进行系列化
     Include.Include.ALWAYS 默认
     Include.NON_DEFAULT 属性为默认值不序列化
     Include.NON_EMPTY 属性为 空（""） 或者为 NULL 都不序列化，则返回的json是没有这个字段的。这样对移动端会更省流量
     Include.NON_NULL 属性为 NULL 不序列化
     */
    public JacksonBuilder setSerializationInclusion(JsonInclude.Include incl) {
        objectMapper.setSerializationInclusion(incl);
        return this;
    }

    /**
     * 下划线转驼峰
     */
    public JacksonBuilder setPropertyNamingStrategy() {
        objectMapper.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        return this;
    }

    /**
     * 是否将 空字符("")串 当作 null 对象
     */
    public JacksonBuilder configure(DeserializationFeature f, boolean state) {
        objectMapper.configure(f, state);
        return this;
    }

    /**
     * 自定义日期格式化,设置为东八区的时区
     */
    public JacksonBuilder setDateFormat(){
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.setTimeZone(TimeZone.getTimeZone("GMT+8"));
        objectMapper.setDateFormat(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss"));
        return this;
    }

    public ObjectMapper build() {
        return objectMapper;
    }
}
