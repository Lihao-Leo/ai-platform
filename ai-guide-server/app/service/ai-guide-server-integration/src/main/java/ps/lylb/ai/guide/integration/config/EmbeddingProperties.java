package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Embedding 服务配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "embedding.api")
public class EmbeddingProperties {

    private String baseUrl;

    private String apiKey;

    private String model = "text-embedding-v4";

    private int connectTimeout = 500;

    private int readTimeout = 800;
}
