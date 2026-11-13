package ps.lylb.ai.knowledge.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * Ollama embedding 配置（bge-m3，1024 维，与 Milvus v2 集合及 guide-server 查询侧同口径）
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "embedding.ollama")
public class EmbeddingProperties {

    /** Ollama 地址 */
    private String url = "http://127.0.0.1:11434";

    /** embedding 模型 */
    private String model = "bge-m3";

    /** 向量维度（校验用，实际以响应为准） */
    private int dim = 1024;

    /** 单批编码文本数上限（Ollama 批量有条数限制，超限 400 时自动减半重试） */
    private int batchSize = 16;

    @Bean("ollamaRestTemplate")
    public RestTemplate ollamaRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1000);
        factory.setReadTimeout(60000);
        return new RestTemplate(factory);
    }
}
