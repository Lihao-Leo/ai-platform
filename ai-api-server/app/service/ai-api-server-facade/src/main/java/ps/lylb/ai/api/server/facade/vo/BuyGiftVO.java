package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class BuyGiftVO implements Serializable {

    /**
     * 买赠商品编码集合
     */
    private List<Long> buyItemCodes;

    /**
     * 买赠商品名称集合
     */
    private List<String> buyItemNames;

}
