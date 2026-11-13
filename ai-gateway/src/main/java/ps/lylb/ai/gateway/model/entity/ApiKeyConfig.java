package ps.lylb.ai.gateway.model.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

/**
 * API密钥配置实体
 */
@Data
@Table("ews_ai_api_key_config")
public class ApiKeyConfig {


    private Long id;

    private String apiKey;

    private String callerId;

    private String callerName;

    /** 状态: 0-禁用 1-启用 */
    private Integer status;

    /** 限流QPS阈值 */
    private Integer rateLimit;

    /** IP白名单,逗号分隔 */
    private String ipWhitelist;

    private Integer isDeleted;

    private String createBy;

    private String updateBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
