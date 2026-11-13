package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 获取活动时间区间响应
 *
 * @author: Chen
 * @date: 2026/4/22
 */
@Data
public class GetPromotionTimeIntervalsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 活动时间区间列表
     */
    private List<PromotionTimeIntervalVO> promotionTimeIntervals;
}
