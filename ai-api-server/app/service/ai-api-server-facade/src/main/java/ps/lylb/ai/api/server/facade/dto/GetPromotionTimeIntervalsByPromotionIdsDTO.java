package ps.lylb.ai.api.server.facade.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 根据活动ID列表获取活动时间区间请求
 *
 * @author: Chen
 * @date: 2026/4/22
 */
@Data
public class GetPromotionTimeIntervalsByPromotionIdsDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 活动ID列表或字符串（支持分隔符：`,;，；`）
     */
    private Object promotionIds;

    /**
     * 门店编号
     */
    @NotBlank(message = "storeNo不能为空")
    private String storeNo;
}
