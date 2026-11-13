package ps.lylb.ai.guide.integration.fact;

import java.util.List;
import java.util.Map;

/**
 * 价格事实客户端（字段级 TTL 60s）
 */
public interface PriceFactClient {

    /**
     * 批量查询价格事实
     *
     * @param skuIds SKU 列表
     * @return skuId → 价格事实；价格缺失的 ID 返回 price=null 条目
     */
    Map<String, PriceFact> batchQuery(List<String> skuIds);
}
