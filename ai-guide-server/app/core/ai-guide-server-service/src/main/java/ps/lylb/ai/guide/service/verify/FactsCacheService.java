package ps.lylb.ai.guide.service.verify;

import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.StockFact;

import java.util.List;
import java.util.Map;

/**
 * 事实字段级 TTL 缓存服务（R4）
 * 批量优先：一次核验批次对每类事实只做一次批量回源（≥20 ID）；
 * 缓存命中部分直接返回，仅缺失 ID 走一次批量调用补齐。
 * TTL：上下架/门店可售 300s；价格 60s；库存 30s；活动档期 300s（开始/结束前后 10 分钟强制回源）
 */
public interface FactsCacheService {

    /**
     * 批量取商品事实（上下架/门店范围），缺失 ID 批量回源
     */
    Map<String, ProductFact> batchGetProducts(List<String> skuIds, String storeCode);

    /**
     * 批量取价格事实
     */
    Map<String, PriceFact> batchGetPrices(List<String> skuIds);

    /**
     * 批量取库存事实
     */
    Map<String, StockFact> batchGetStocks(List<String> skuIds, String storeCode);

    /**
     * 批量取活动事实（档期边界窗口强制回源）
     */
    Map<String, ActivityFact> batchGetActivities(List<String> activityIds);
}
