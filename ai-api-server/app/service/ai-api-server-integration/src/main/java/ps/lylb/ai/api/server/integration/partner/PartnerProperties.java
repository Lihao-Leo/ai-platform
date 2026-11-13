package ps.lylb.ai.api.server.integration.partner;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * partner 开放平台接入配置。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Data
@Component
@ConfigurationProperties(prefix = "partner.openapi")
public class PartnerProperties {

    /** 网关基址，如 http://partner-openapi-uat.example.com */
    private String baseUrl;

    /** 应用标识 */
    private String appId;

    /** 明文 secret（仅用于本地签名，勿外泄；生产建议走 Apollo） */
    private String secret;

    /** 换 token 路径 */
    private String tokenPath = "/openapi/api/token/v2";

    /** 按门店号批量查门店信息路径 */
    private String storeListPath = "/openapi/api/staff/new/interface/getStoreListByCodes";

    /** 连接超时(ms) */
    private int connectTimeoutMs = 8000;

    /** 读超时(ms) */
    private int readTimeoutMs = 20000;
}
