package ps.lylb.ai.api.server.model;

import lombok.Data;

import java.io.Serializable;

/**
 * @author: Chen
 * @date: 2026/4/21
 */
@Data
public class BuyGiftModel implements Serializable {

    private Long itemCode;
    private String itemName;

}
