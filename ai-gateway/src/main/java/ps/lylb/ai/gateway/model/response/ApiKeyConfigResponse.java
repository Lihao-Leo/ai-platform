package ps.lylb.ai.gateway.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * API Key 配置响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiKeyConfigResponse {

    private Long id;

    /** API密钥（列表/详情脱敏，创建时返回完整） */
    private String apiKey;

    private String callerId;

    private String callerName;

    /** 状态: 0-禁用 1-启用 */
    private Integer status;

    /** 限流QPS阈值 */
    private Integer rateLimit;

    /** IP白名单 */
    private String ipWhitelist;

    /** 创建时间戳 */
    private Long createTime;

    /** 更新时间戳 */
    private Long updateTime;
}
