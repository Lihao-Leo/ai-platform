package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Dify 工作流配置（L4 生成层，R5：4节点契约工作流）
 */
@Data
@Component
@ConfigurationProperties(prefix = "dify.workflow")
public class DifyWorkflowProperties {

    private String baseUrl;

    private String apiKey;

    private int connectTimeout = 1000;

    private int readTimeout = 1500;

    /** 429/5xx 重试次数（生成层预算 900ms，最多重试1次） */
    private int retryMaxAttempts = 2;

    private long retryInterval = 100;

    /** 工作流用户标识（Langfuse trace user 映射） */
    private String user = "guide-server";
}
