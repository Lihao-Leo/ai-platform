package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 活动商品信息VO
 *
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class PromotionItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 商品ID
     */
    private String id;

    /**
     * 品牌
     */
    private String brand;

    /**
     * 商品名称
     */
    private String itemName;

}
