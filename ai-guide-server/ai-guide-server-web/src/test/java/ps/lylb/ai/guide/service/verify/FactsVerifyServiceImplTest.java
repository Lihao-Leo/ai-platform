package ps.lylb.ai.guide.service.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.StockFact;
import ps.lylb.ai.guide.model.enums.ExcludeReasonEnum;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.service.verify.impl.FactsVerifyServiceImpl;
import ps.lylb.ai.guide.util.BusinessException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * L3.5 核验单测（R4 核心）：
 * 剔除 OFF_SHELF/NOT_IN_STORE/ACTIVITY_ENDED/NOT_FOUND；
 * UNKNOWN 不猜测 + forbidden_topics；库存 0 保留商品改调货；answer_ground 渲染。
 */
class FactsVerifyServiceImplTest {

    private FactsVerifyServiceImpl verifyService;

    private FactsCacheService factsCacheService;

    @BeforeEach
    void setUp() {
        factsCacheService = mock(FactsCacheService.class);
        verifyService = new FactsVerifyServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(verifyService, "factsCacheService", factsCacheService);
    }

    private Candidate sku(String id) {
        return Candidate.builder().sourceId(id).sourceType("SKU").score(1.0).snippet("").build();
    }

    private Candidate activity(String id) {
        return Candidate.builder().sourceId(id).sourceType("ACTIVITY").score(1.0).snippet("").build();
    }

    private ProductFact product(String id, String saleStatus, String storeScope) {
        ProductFact fact = new ProductFact();
        fact.setSkuId(id);
        fact.setTitle("商品" + id);
        fact.setBrand("品牌");
        fact.setCategory("面霜");
        fact.setSaleStatus(saleStatus);
        fact.setStoreScope(storeScope);
        return fact;
    }

    private PriceFact price(String id, String price) {
        PriceFact fact = new PriceFact();
        fact.setSkuId(id);
        fact.setPrice(price == null ? null : new BigDecimal(price));
        return fact;
    }

    private StockFact stock(String id, Integer quantity) {
        StockFact fact = new StockFact();
        fact.setSkuId(id);
        fact.setStoreCode("S001");
        fact.setQuantity(quantity);
        return fact;
    }

    private ActivityFact activityFact(String id, String phase, String storeScope) {
        ActivityFact fact = new ActivityFact();
        fact.setActivityId(id);
        fact.setTitle("活动" + id);
        fact.setDescription("满199减30");
        fact.setPhase(phase);
        fact.setStartAt(LocalDateTime.now().minusDays(1));
        fact.setEndAt(LocalDateTime.now().plusDays(1));
        fact.setStoreScope(storeScope);
        return fact;
    }

    @Test
    void normalSkuAliveWithFullFacts() {
        when(factsCacheService.batchGetProducts(anyList(), eq("S001")))
                .thenReturn(mapOf("P001", product("P001", "ON_SALE", "*")));
        when(factsCacheService.batchGetPrices(anyList()))
                .thenReturn(mapOf("P001", price("P001", "259.00")));
        when(factsCacheService.batchGetStocks(anyList(), eq("S001")))
                .thenReturn(mapOf("P001", stock("P001", 15)));

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(sku("P001"))), "S001", "免责");

        assertEquals(1, factsPackage.getAliveCount());
        assertEquals("259.00", factsPackage.getItems().get(0).getFields().get("price"));
        assertTrue(factsPackage.getForbiddenTopics().isEmpty());
        assertTrue(factsPackage.getAnswerGround().contains("259.00"));
        assertTrue(factsPackage.getAnswerGround().contains("本店有货"));
    }

    @Test
    void offShelfExcluded() {
        when(factsCacheService.batchGetProducts(anyList(), eq("S001")))
                .thenReturn(mapOf("P003", product("P003", "OFF_SALE", "*")));
        when(factsCacheService.batchGetPrices(anyList())).thenReturn(new HashMap<>());
        when(factsCacheService.batchGetStocks(anyList(), eq("S001"))).thenReturn(new HashMap<>());

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(sku("P003"))), "S001", "免责");

        assertEquals(0, factsPackage.getAliveCount());
        assertEquals(ExcludeReasonEnum.OFF_SHELF.getCode(),
                factsPackage.getExcluded().get(0).getReason());
    }

    @Test
    void notInStoreExcluded() {
        when(factsCacheService.batchGetProducts(anyList(), eq("S001")))
                .thenReturn(mapOf("P007", product("P007", "ON_SALE", "S002")));

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(sku("P007"))), "S001", "免责");

        assertEquals(ExcludeReasonEnum.NOT_IN_STORE.getCode(),
                factsPackage.getExcluded().get(0).getReason());
    }

    @Test
    void activityEndedExcluded() {
        when(factsCacheService.batchGetActivities(anyList()))
                .thenReturn(mapOf("A003", activityFact("A003", "ENDED", "*")));

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(activity("A003"))), "S001", "免责");

        assertEquals(ExcludeReasonEnum.ACTIVITY_ENDED.getCode(),
                factsPackage.getExcluded().get(0).getReason());
    }

    @Test
    void missingPriceAddsForbiddenTopic() {
        when(factsCacheService.batchGetProducts(anyList(), eq("S001")))
                .thenReturn(mapOf("P006", product("P006", "ON_SALE", "*")));
        // 价格字段缺失（price=null 条目）
        when(factsCacheService.batchGetPrices(anyList()))
                .thenReturn(mapOf("P006", price("P006", null)));
        when(factsCacheService.batchGetStocks(anyList(), eq("S001")))
                .thenReturn(mapOf("P006", stock("P006", 5)));

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(sku("P006"))), "S001", "免责");

        assertEquals(1, factsPackage.getAliveCount());
        assertTrue(factsPackage.getForbiddenTopics().contains("价格"));
        assertFalse(factsPackage.getItems().get(0).getFields().containsKey("price"));
        assertEquals("PARTIAL", factsPackage.getItems().get(0).getStatus());
    }

    @Test
    void zeroStockKeepsItemWithTransferHint() {
        when(factsCacheService.batchGetProducts(anyList(), eq("S001")))
                .thenReturn(mapOf("P004", product("P004", "ON_SALE", "*")));
        when(factsCacheService.batchGetPrices(anyList()))
                .thenReturn(mapOf("P004", price("P004", "49.00")));
        when(factsCacheService.batchGetStocks(anyList(), eq("S001")))
                .thenReturn(mapOf("P004", stock("P004", 0)));

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(sku("P004"))), "S001", "免责");

        // 库存 0 不剔除，保留商品但标记调货
        assertEquals(1, factsPackage.getAliveCount());
        assertEquals("0", factsPackage.getItems().get(0).getFields().get("stock_quantity"));
        assertEquals("NEED_TRANSFER", factsPackage.getItems().get(0).getFields().get("stock_hint"));
        assertTrue(factsPackage.getAnswerGround().contains("调货"));
    }

    @Test
    void verifyFailureMarksUnknownNotGuess() {
        when(factsCacheService.batchGetProducts(anyList(), eq("S001")))
                .thenThrow(new BusinessException("核验超时"));

        FactsPackage factsPackage = verifyService.verifyAndPackage(
                new ArrayList<>(Collections.singletonList(sku("P001"))), "S001", "免责");

        assertEquals(0, factsPackage.getAliveCount());
        assertTrue(factsPackage.getForbiddenTopics().contains("价格"));
        assertTrue(factsPackage.getForbiddenTopics().contains("库存"));
    }

    private <K, V> Map<K, V> mapOf(K key, V value) {
        Map<K, V> map = new HashMap<>();
        map.put(key, value);
        return map;
    }
}
