package ps.lylb.ai.guide.integration.langfuse;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * Langfuse RestTemplate（低频观测流量，超时宽松）
 */
@Configuration
public class LangfuseRestTemplateFactory {

    @org.springframework.beans.factory.annotation.Qualifier("langfuseRestTemplate")
    @org.springframework.context.annotation.Bean("langfuseRestTemplate")
    public RestTemplate langfuseRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(10000);
        return new RestTemplate(factory);
    }
}
