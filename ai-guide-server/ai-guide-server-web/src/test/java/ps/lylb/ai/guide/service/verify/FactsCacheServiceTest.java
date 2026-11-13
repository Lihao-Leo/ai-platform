package ps.lylb.ai.guide.service.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.ActivityFactClient;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.PriceFactClient;
import ps.lylb.ai.guide.integration.fact.ProductFactClient;
import ps.lylb.ai.guide.integration.fact.StockFactClient;
import ps.lylb.ai.guide.service.verify.impl.FactsCacheServiceImpl;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 事实字段级 TTL 缓存单测：缓存命中跳过回源；活动档期边界强制回源
 */
class FactsCacheServiceTest {

    private FactsCacheServiceImpl factsCacheService;

    private StringRedisTemplate stringRedisTemplate;

    private ValueOperations<String, String> valueOperations;

    private ActivityFactClient activityFactClient;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        factsCacheService = new FactsCacheServiceImpl();
        stringRedisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.multiGet(anyList())).thenReturn(null);
        org.springframework.test.util.ReflectionTestUtils.setField(factsCacheService,
                "stringRedisTemplate", stringRedisTemplate);
        activityFactClient = mock(ActivityFactClient.class);
        org.springframework.test.util.ReflectionTestUtils.setField(factsCacheService,
                "activityFactClient", activityFactClient);
        org.springframework.test.util.ReflectionTestUtils.setField(factsCacheService,
                "productFactClient", Mockito.mock(ProductFactClient.class));
        org.springframework.test.util.ReflectionTestUtils.setField(factsCacheService,
                "stockFactClient", Mockito.mock(StockFactClient.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void activityFetchedAndCached() {
        ActivityFact fact = new ActivityFact();
        fact.setActivityId("A001");
        fact.setTitle("满199减30");
        fact.setPhase("ONGOING");
        // 档期远离边界（1天后结束）→ 不触发边界回源
        fact.setStartAt(LocalDateTime.now().minusDays(2));
        fact.setEndAt(LocalDateTime.now().plusDays(1));
        Map<String, ActivityFact> fetched = new HashMap<>();
        fetched.put("A001", fact);
        when(activityFactClient.batchQuery(anyList())).thenReturn(fetched);

        Map<String, ActivityFact> result =
                factsCacheService.batchGetActivities(Arrays.asList("A001"));

        assertEquals(1, result.size());
        assertEquals("满199减30", result.get("A001").getTitle());
        // 首次批量回源恰好 1 次（无边界二次回源）
        verify(activityFactClient, times(1)).batchQuery(anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void activityEdgeForcesRefresh() {
        ActivityFact fact = new ActivityFact();
        fact.setActivityId("A001");
        fact.setPhase("ONGOING");
        // 档期结束前 5 分钟 → 边界窗口内，必须强制回源（缓存命中也要绕过）
        fact.setStartAt(LocalDateTime.now().minusDays(2));
        fact.setEndAt(LocalDateTime.now().plusMinutes(5));
        Map<String, ActivityFact> fetched = new HashMap<>();
        fetched.put("A001", fact);
        when(activityFactClient.batchQuery(anyList())).thenReturn(fetched);

        factsCacheService.batchGetActivities(Arrays.asList("A001"));

        // 首次回源 + 边界强制回源 = 至少 2 次
        verify(activityFactClient, Mockito.atLeast(2)).batchQuery(anyList());
    }

    @Test
    void priceFetchedWhenCacheMiss() {
        PriceFactClient priceFactClient = mock(PriceFactClient.class);
        org.springframework.test.util.ReflectionTestUtils.setField(factsCacheService,
                "priceFactClient", priceFactClient);
        PriceFact priceFact = new PriceFact();
        priceFact.setSkuId("P001");
        priceFact.setPrice(new BigDecimal("259.00"));
        Map<String, PriceFact> fetched = new HashMap<>();
        fetched.put("P001", priceFact);
        when(priceFactClient.batchQuery(anyList())).thenReturn(fetched);

        Map<String, PriceFact> result = factsCacheService.batchGetPrices(Arrays.asList("P001"));

        assertNotNull(result.get("P001"));
        verify(priceFactClient, times(1)).batchQuery(anyList());
        // 结果回填缓存
        verify(valueOperations, times(1)).set(anyString(), anyString(), any(java.time.Duration.class));
    }
}
