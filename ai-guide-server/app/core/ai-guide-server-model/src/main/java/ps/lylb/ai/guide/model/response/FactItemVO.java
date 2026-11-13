package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 答案引用的事实摘要（R4：带快照时刻，可溯源）
 */
@Data
public class FactItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 事实主体ID（SKU/活动） */
    private String sourceId;

    /** 主体类型：SKU/ACTIVITY */
    private String sourceType;

    /** 核验状态：OK/PARTIAL/UNKNOWN */
    private String status;

    /** 快照时刻（毫秒时间戳） */
    private Long snapshotAt;

    /** 事实字段摘要（field→value） */
    private Map<String, String> fields;

    /** 是否被剔除 */
    private Boolean excluded;

    /** 剔除原因 */
    private String excludeReason;
}
