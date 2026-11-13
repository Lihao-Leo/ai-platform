package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 活动时间区间VO
 *
 * @author: Chen
 * @date: 2026/4/22
 */
@Data
public class PromotionTimeIntervalVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 活动ID
     */
    private String promotionId;

    /**
     * 活动开始时间
     */
    private String promotionStartTime;

    /**
     * 活动结束时间
     */
    private String promotionEndTime;
}
