package ps.lylb.ai.guide.integration.mock;

import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.ProductFact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Mock 样例数据完整性单测（覆盖核验分支的样例场景）
 */
class MockFactDataHolderTest {

    @Test
    void normalSkuWithPriceAndStock() {
        ProductFact product = MockFactDataHolder.product("P001");
        assertNotNull(product);
        assertEquals("ON_SALE", product.getSaleStatus());
        assertTrue(product.isAvailableInStore("S001"));
        PriceFact price = MockFactDataHolder.price("P001");
        assertEquals("259.00", price.getPrice().toPlainString());
        assertEquals(15, MockFactDataHolder.stock("P001", "S001").getQuantity());
    }

    @Test
    void offShelfSku() {
        assertEquals("OFF_SALE", MockFactDataHolder.product("P003").getSaleStatus());
    }

    @Test
    void zeroStockSku() {
        assertEquals(0, MockFactDataHolder.stock("P004", "S001").getQuantity());
    }

    @Test
    void missingPriceSku() {
        PriceFact price = MockFactDataHolder.price("P006");
        assertNotNull(price);
        assertNull(price.getPrice());
    }

    @Test
    void storeLimitedSku() {
        ProductFact product = MockFactDataHolder.product("P007");
        assertTrue(product.isAvailableInStore("S002"));
        assertEquals(false, product.isAvailableInStore("S001"));
    }

    @Test
    void activitiesCoverThreePhase() {
        assertEquals("ONGOING", MockFactDataHolder.activity("A001").getPhase());
        assertEquals("UPCOMING", MockFactDataHolder.activity("A002").getPhase());
        assertEquals("ENDED", MockFactDataHolder.activity("A003").getPhase());
    }

    @Test
    void unknownIdReturnsNull() {
        assertNull(MockFactDataHolder.product("P999"));
        assertNull(MockFactDataHolder.activity("A999"));
    }
}
