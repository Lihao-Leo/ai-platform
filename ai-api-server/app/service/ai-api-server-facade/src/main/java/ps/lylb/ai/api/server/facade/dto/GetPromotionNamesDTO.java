package ps.lylb.ai.api.server.facade.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 获取活动名称请求
 *
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class GetPromotionNamesDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 门店编号
     */
    @NotBlank(message = "storeNo不能为空")
    private String storeNo;
}