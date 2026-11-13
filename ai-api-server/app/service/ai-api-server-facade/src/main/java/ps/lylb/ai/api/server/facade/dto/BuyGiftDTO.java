package ps.lylb.ai.api.server.facade.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class BuyGiftDTO implements Serializable {

    /**
     * 促销活动id
     */
    @NotBlank(message = "促销id不能为空")
    private String promotionId;

}
