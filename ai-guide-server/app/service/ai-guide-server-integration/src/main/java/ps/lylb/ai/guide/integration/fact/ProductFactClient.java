package ps.lylb.ai.guide.integration.fact;

import java.util.List;
import java.util.Map;

/**
 * 商品事实客户端（L3.5 批量回源：一次调用 ≥20 ID）
 */
public interface ProductFactClient {

    /**
     * 批量查询商品事实（上下架/门店可售）
     *
     * @param skuIds SKU 列表
     * @return skuId → 商品事实；查无的 ID 不在返回中
     */
    Map<String, ProductFact> batchQuery(List<String> skuIds);
}
