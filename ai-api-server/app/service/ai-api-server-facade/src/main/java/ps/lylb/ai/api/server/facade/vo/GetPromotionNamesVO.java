package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 获取活动名称响应
 *
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class GetPromotionNamesVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 活动名称列表
     */
    private List<String> promotionNames;

}