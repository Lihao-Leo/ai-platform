package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ES 检索栈配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "es")
public class EsProperties {

    private List<String> addresses;

    private String username;

    private String password;

    /** 索引前缀：guide_sku / guide_activity */
    private String indexPrefix = "guide_";
}
