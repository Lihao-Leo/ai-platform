package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 降级联测故障注入配置（guide.chaos.*，仅本地/联调开启）
 */
@Data
@Component
@ConfigurationProperties(prefix = "guide.chaos")
public class ChaosProperties {

    /** Dify 生成故障注入（验证 L1 生成降级） */
    private boolean difyFail = false;

    /** 核验故障注入（验证 L2/L3 核验降级） */
    private boolean verifyFail = false;

    /** 检索故障注入（验证 L4 检索降级） */
    private boolean retrievalFail = false;
}
