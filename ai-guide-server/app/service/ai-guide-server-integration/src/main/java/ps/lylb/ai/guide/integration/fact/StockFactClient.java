package ps.lylb.ai.guide.integration.fact;

import java.util.List;
import java.util.Map;

/**
 * 库存事实客户端（字段级 TTL 30s）
 */
public interface StockFactClient {

    /**
     * 批量查询门店库存事实
     *
     * @param skuIds    SKU 列表
     * @param storeCode 门店编码
     * @return skuId → 库存事实
     */
    Map<String, StockFact> batchQuery(List<String> skuIds, String storeCode);
}
