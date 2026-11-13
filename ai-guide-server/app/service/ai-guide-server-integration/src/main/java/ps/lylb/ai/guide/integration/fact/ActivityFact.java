package ps.lylb.ai.guide.integration.fact;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 活动事实（R4 回源快照，档期前后 10 分钟窗口强制回源）
 */
@Data
public class ActivityFact implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 活动 ID */
    private String activityId;

    /** 活动标题 */
    private String title;

    /** 活动描述（满减/折扣等静态描述） */
    private String description;

    /** 档期状态: ONGOING/UPCOMING/ENDED */
    private String phase;

    /** 开始时间 */
    private LocalDateTime startAt;

    /** 结束时间 */
    private LocalDateTime endAt;

    /** 适用门店范围（CSV；"*"=全部门店） */
    private String storeScope = "*";

    public boolean isOngoing() {
        return "ONGOING".equals(phase);
    }

    public boolean isEnded() {
        return "ENDED".equals(phase);
    }
}
