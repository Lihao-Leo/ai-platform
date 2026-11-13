package ps.lylb.ai.guide.integration.langfuse;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Langfuse 观测平台配置（本地 docker :3000）
 * API Key 在 Langfuse UI（项目 Settings → API Keys）创建
 */
@Data
@Component
@ConfigurationProperties(prefix = "langfuse")
public class LangfuseProperties {

    /** 是否启用（缺 Key 时关闭，客户端不注册） */
    private boolean enabled = false;

    /** Langfuse 地址 */
    private String url = "http://localhost:3000";

    /** 项目 Public Key */
    private String publicKey = "";

    /** 项目 Secret Key */
    private String secretKey = "";

    /** 异步上报队列大小（防内存膨胀，超出丢弃并告警） */
    private int queueCapacity = 5000;

    /** 采集：单次拉取 trace 条数 */
    private int collectPageSize = 50;
}
