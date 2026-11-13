package ps.lylb.ai.guide.integration.fact;

import lombok.Data;

import java.io.Serializable;

/**
 * 库存事实（R4 回源快照，字段级 TTL 30s）
 * quantity=0：保留商品但话术改调货/到货通知，不承诺现货
 */
@Data
public class StockFact implements Serializable {

    private static final long serialVersionUID = 1L;

    /** SKU ID */
    private String skuId;

    /** 门店编码 */
    private String storeCode;

    /** 可售库存数量；null=库存未知 */
    private Integer quantity;
}
