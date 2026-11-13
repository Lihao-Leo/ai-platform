package ps.lylb.ai.api.server.facade.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 根据商品编码获取活动商品列表请求
 *
 * @author: Chen
 * @date: 2026/4/22
 */
@Data
public class GetPromotionItemsByItemCodeDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 商品编码
     */
    @NotBlank(message = "itemCode不能为空")
    private String itemCode;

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
