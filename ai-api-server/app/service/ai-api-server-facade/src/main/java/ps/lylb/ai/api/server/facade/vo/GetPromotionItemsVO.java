package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 根据活动名称获取商品列表响应
 *
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class GetPromotionItemsVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 商品列表
     */
    private List<PromotionItemVO> items;
}
