package ps.lylb.ai.guide.service.verify.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.ActivityFactClient;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.PriceFactClient;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.ProductFactClient;
import ps.lylb.ai.guide.integration.fact.StockFact;
import ps.lylb.ai.guide.integration.fact.StockFactClient;
import ps.lylb.ai.guide.model.constants.RedisKeyConstants;
import ps.lylb.ai.guide.util.JsonUtil;
import ps.lylb.ai.guide.service.verify.FactsCacheService;

import javax.annotation.Resource;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 事实字段级 TTL 缓存实现
 * 批量 Cache Aside：Redis multiGet → 缺失 ID 一次批量回源 → 回填缓存；
 * 回源失败抛 BusinessException（由核验层按 UNKNOWN 处理，不猜测）
 * 活动档期开始/结束前后 10 分钟窗口内绕过缓存强制回源
 */
@Slf4j
@Service
public class FactsCacheServiceImpl implements FactsCacheService {

    @Resource
    private ProductFactClient productFactClient;

    @Resource
    private PriceFactClient priceFactClient;

    @Resource
    private StockFactClient stockFactClient;

    @Resource
    private ActivityFactClient activityFactClient;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Value("${guide.cache.ttl-sale-seconds:300}")
    private long ttlSaleSeconds = 300;

    @Value("${guide.cache.ttl-price-seconds:60}")
    private long ttlPriceSeconds = 60;

    @Value("${guide.cache.ttl-stock-seconds:30}")
    private long ttlStockSeconds = 30;

    @Value("${guide.cache.ttl-activity-seconds:300}")
    private long ttlActivitySeconds = 300;

    @Value("${guide.cache.activity-edge-force-minutes:10}")
    private long activityEdgeForceMinutes = 10;

    @Override
    public Map<String, ProductFact> batchGetProducts(List<String> skuIds, String storeCode) {
        return batchGet(skuIds,
                id -> String.format(RedisKeyConstants.FACT_PRODUCT_KEY, storeCode, id),
                ProductFact.class,
                missing -> productFactClient.batchQuery(missing),
                ProductFact::getSkuId,
                ttlSaleSeconds);
    }

    @Override
    public Map<String, PriceFact> batchGetPrices(List<String> skuIds) {
        return batchGet(skuIds,
                id -> String.format(RedisKeyConstants.FACT_PRICE_KEY, id),
                PriceFact.class,
                missing -> priceFactClient.batchQuery(missing),
                PriceFact::getSkuId,
                ttlPriceSeconds);
    }

    @Override
    public Map<String, StockFact> batchGetStocks(List<String> skuIds, String storeCode) {
        return batchGet(skuIds,
                id -> String.format(RedisKeyConstants.FACT_STOCK_KEY, storeCode, id),
                StockFact.class,
                missing -> stockFactClient.batchQuery(missing, storeCode),
                StockFact::getSkuId,
                ttlStockSeconds);
    }

    @Override
    public Map<String, ActivityFact> batchGetActivities(List<String> activityIds) {
        Map<String, ActivityFact> cached = batchGet(activityIds,
                id -> String.format(RedisKeyConstants.FACT_ACTIVITY_KEY, id),
                ActivityFact.class,
                missing -> activityFactClient.batchQuery(missing),
                ActivityFact::getActivityId,
                ttlActivitySeconds);
        // 档期边界窗口强制回源
        List<String> edgeIds = new ArrayList<>();
        for (Map.Entry<String, ActivityFact> entry : cached.entrySet()) {
            if (isActivityEdge(entry.getValue())) {
                edgeIds.add(entry.getKey());
            }
        }
        if (!edgeIds.isEmpty()) {
            log.debug("活动档期边界窗口强制回源: {}", edgeIds);
            Map<String, ActivityFact> fresh = activityFactClient.batchQuery(edgeIds);
            if (fresh != null) {
                for (Map.Entry<String, ActivityFact> entry : fresh.entrySet()) {
                    cached.put(entry.getKey(), entry.getValue());
                    putCache(String.format(RedisKeyConstants.FACT_ACTIVITY_KEY, entry.getKey()),
                            entry.getValue(), ttlActivitySeconds);
                }
            }
        }
        return cached;
    }

    /**
     * 批量 Cache Aside 通用骨架
     */
    private <T> Map<String, T> batchGet(List<String> ids, Function<String, String> keyBuilder,
                                        Class<T> clazz, Function<List<String>, Map<String, T>> fetcher,
                                        Function<T, String> idGetter, long ttlSeconds) {
        Map<String, T> result = new HashMap<>(ids.size() * 2);
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        List<String> missing = new ArrayList<>();
        // 1. 批量查缓存
        try {
            List<String> keys = new ArrayList<>(ids.size());
            Map<String, String> keyToId = new HashMap<>(ids.size() * 2);
            for (String id : ids) {
                String key = keyBuilder.apply(id);
                keys.add(key);
                keyToId.put(key, id);
            }
            List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
            if (values != null) {
                for (int i = 0; i < keys.size(); i++) {
                    String value = values.get(i);
                    String id = keyToId.get(keys.get(i));
                    if (StringUtils.hasText(value)) {
                        T fact = JsonUtil.fromJson(value, clazz);
                        if (fact != null) {
                            result.put(id, fact);
                        }
                    } else {
                        missing.add(id);
                    }
                }
            } else {
                missing.addAll(ids);
            }
        } catch (Exception e) {
            log.warn("事实缓存批量读取失败，全量回源: {}", e.getMessage());
            missing.addAll(ids);
            result.clear();
        }
        // 2. 缺失 ID 一次批量回源
        if (!missing.isEmpty()) {
            Map<String, T> fetched = fetcher.apply(missing);
            if (fetched != null) {
                for (Map.Entry<String, T> entry : fetched.entrySet()) {
                    result.put(entry.getKey(), entry.getValue());
                    putCache(keyBuilder.apply(entry.getKey()), entry.getValue(), ttlSeconds);
                }
            }
        }
        return result;
    }

    /**
     * 档期开始/结束前后 10 分钟窗口：强制回源
     */
    private boolean isActivityEdge(ActivityFact fact) {
        if (fact == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime windowStart = now.minusMinutes(activityEdgeForceMinutes);
        LocalDateTime windowEnd = now.plusMinutes(activityEdgeForceMinutes);
        return isBetween(fact.getStartAt(), windowStart, windowEnd)
                || isBetween(fact.getEndAt(), windowStart, windowEnd);
    }

    private boolean isBetween(LocalDateTime time, LocalDateTime start, LocalDateTime end) {
        if (time == null) {
            return false;
        }
        return !time.isBefore(start) && !time.isAfter(end);
    }

    private void putCache(String key, Object fact, long ttlSeconds) {
        try {
            stringRedisTemplate.opsForValue().set(key, JsonUtil.toJson(fact), Duration.ofSeconds(ttlSeconds));
        } catch (Exception e) {
            log.warn("事实缓存写入失败: key={}, {}", key, e.getMessage());
        }
    }
}
