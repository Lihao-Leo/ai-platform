package ps.lylb.ai.guide.integration.fact;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 价格事实（R4 回源快照，字段级 TTL 60s）
 * price 为 null 表示价格字段缺失 → 进 forbidden_topics（宁可少说不可错说）
 */
@Data
public class PriceFact implements Serializable {

    private static final long serialVersionUID = 1L;

    /** SKU ID */
    private String skuId;

    /** 售价（元），null=价格缺失 */
    private BigDecimal price;

    /** 原价（元），可空 */
    private BigDecimal originalPrice;
}
