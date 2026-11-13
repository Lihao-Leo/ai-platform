package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/**
 * 查询改写（Qwen 小模型，Ollama OpenAI 兼容协议）
 * 属 L2"规则+小模型"的小模型部分：仅指代词/短省略查询触发，失败回退规则拼接
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "guide.rewrite")
public class RewriteProperties {

    /** 是否启用 LLM 改写（关闭则纯规则拼接） */
    private boolean llmEnabled = false;

    /** Ollama 地址 */
    private String llUrl = "http://127.0.0.1:11434";

    /** 改写模型 */
    private String llModel = "qwen2.5:1.5b-instruct-q4_K_M";

    @Bean("llmRewriteRestTemplate")
    public RestTemplate llmRewriteRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(300);
        factory.setReadTimeout(30000);  // 30s：容忍 Ollama 模型冷加载；正常热态 ~400ms
        return new RestTemplate(factory);
    }
}
