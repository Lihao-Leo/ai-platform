package ps.lylb.ai.api.server.facade.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.util.List;

/**
 * 根据活动ID列表获取商品列表请求
 *
 * @author: Chen
 * @date: 2026/4/22
 */
@Data
public class GetPromotionItemsByPromotionIdsDTO implements Serializable {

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

    /**
     * 返回数量，默认5
     */
    @Max(value = 50, message = "返回数量不能超过50")
    private Integer num = 5;

}
