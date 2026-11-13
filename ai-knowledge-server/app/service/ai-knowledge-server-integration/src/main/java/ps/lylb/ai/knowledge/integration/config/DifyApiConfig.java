package ps.lylb.ai.knowledge.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * Dify API 配置
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "dify.api")
public class DifyApiConfig {

    private String baseUrl;
    private String apiKey;
    private int connectTimeout = 5000;
    private int readTimeout = 30000;
    private int retryMaxAttempts = 3;
    private long retryInterval = 200;
    private String datasetPrefix = "";
    private String embeddingModel = "Qwen/Qwen3-Embedding-8B";
    private String embeddingModelProvider = "langgenius/siliconflow/siliconflow";

    @Bean("difyRestTemplate")
    public RestTemplate difyRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(readTimeout);
        return new RestTemplate(factory);
    }
}
