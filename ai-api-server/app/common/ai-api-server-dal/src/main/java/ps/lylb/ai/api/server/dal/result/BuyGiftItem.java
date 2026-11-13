package ps.lylb.ai.api.server.dal.result;

import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.io.Serializable;

/**
 * @author: Chen
 * @date: 2026/4/22
 */
@Data
public class BuyGiftItem implements Serializable {

    private static final long serialVersionUID = 1L;
    /**
     * 商品编码
     */
    @TableField("ITEM_CODE")
    private Long itemCode;

    /**
     * 商品名称
     */
    @TableField("ITEM_NAME")
    private String itemName;

}
