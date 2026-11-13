package ps.lylb.ai.gateway.model.request;

import lombok.Data;

/**
 * API Key 创建请求
 */
@Data
public class ApiKeyCreateRequest {

    /** 调用方名称 */
    private String callerName;

    /** 状态: 0-禁用 1-启用，默认1 */
    private Integer status;

    /** 限流QPS阈值，默认20 */
    private Integer rateLimit;

    /** IP白名单，逗号分隔 */
    private String ipWhitelist;
}
