package ps.lylb.ai.guide.web.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * 外部 HTTP 客户端配置
 * 不同下游独立 RestTemplate，超时相互隔离
 */
@Configuration
public class RestTemplateConfig {

    /**
     * Dify 工作流（L4 生成）：预算 900ms，读超时留出余量
     */
    @Bean("difyRestTemplate")
    public RestTemplate difyRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(1500);
        return new RestTemplate(factory);
    }

    /**
     * 事实核验批量回源（L3.5）：预算 250ms
     */
    @Bean("factRestTemplate")
    public RestTemplate factRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(300);
        factory.setReadTimeout(500);
        return new RestTemplate(factory);
    }

    /**
     * NLP 能力服务（embedding/意图小分类）：CPU 推理留出余量
     */
    @Bean("embeddingRestTemplate")
    public RestTemplate embeddingRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(500);
        factory.setReadTimeout(2000);
        return new RestTemplate(factory);
    }
}
