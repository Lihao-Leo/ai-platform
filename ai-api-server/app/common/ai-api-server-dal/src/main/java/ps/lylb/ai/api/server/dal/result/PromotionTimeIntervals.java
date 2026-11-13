package ps.lylb.ai.api.server.dal.result;

import lombok.Data;

import java.io.Serializable;

/**
 * @author: Chen
 * @date: 2026/4/23
 */
@Data
public class PromotionTimeIntervals implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 活动ID字符串
     */
    private String promotionId;

    /**
     * 开始时间
     */
    private String promotionStartTime;

    /**
     * 结束时间
     */
    private String promotionEndTime;

}
