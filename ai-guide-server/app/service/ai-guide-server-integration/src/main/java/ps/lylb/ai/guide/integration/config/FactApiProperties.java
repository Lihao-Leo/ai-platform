package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 事实核验批量回源接口配置（L3.5）
 * 商品/价格/库存/活动四类批量查询接口地址
 */
@Data
@Component
@ConfigurationProperties(prefix = "fact.api")
public class FactApiProperties {

    private String productBaseUrl;

    private String priceBaseUrl;

    private String stockBaseUrl;

    private String activityBaseUrl;

    /** 单次批量上限（方案要求 ≥20 ID） */
    private int batchSize = 50;
}
