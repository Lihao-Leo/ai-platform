package ps.lylb.ai.guide.service.intent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.service.intent.impl.SlotExtractorImpl;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 槽位抽取单测
 */
class SlotExtractorTest {

    private SlotExtractorImpl slotExtractor;

    @BeforeEach
    void setUp() {
        slotExtractor = new SlotExtractorImpl();
    }

    @Test
    void priceRangeExtract() {
        SlotResult slots = slotExtractor.extract("100-300元的面霜", null);
        assertEquals("面霜", slots.getCategory());
        assertEquals(new BigDecimal("100"), slots.getPriceMin());
        assertEquals(new BigDecimal("300"), slots.getPriceMax());
    }

    @Test
    void priceMaxExtract() {
        SlotResult slots = slotExtractor.extract("300元以内的精华", null);
        assertEquals("精华", slots.getCategory());
        assertEquals(new BigDecimal("300"), slots.getPriceMax());
    }

    @Test
    void audienceAndEfficacy() {
        SlotResult slots = slotExtractor.extract("敏感肌控油用什么洗面奶", null);
        assertEquals("敏感肌", slots.getAudience());
        assertEquals("控油", slots.getEfficacy());
        assertEquals("洗面奶", slots.getCategory());
    }

    @Test
    void mentionedSkuMerged() {
        SlotResult slots = slotExtractor.extract("这款怎么样", Arrays.asList("P001", "P002"));
        assertEquals(2, slots.getSkuIds().size());
    }

    @Test
    void textSkuExtracted() {
        SlotResult slots = slotExtractor.extract("P001 现在多少钱", null);
        assertTrue(slots.getSkuIds().contains("P001"));
    }

    @Test
    void noSlotWhenPlainChat() {
        SlotResult slots = slotExtractor.extract("你好呀", null);
        assertTrue(slots.isEmpty());
        assertNull(slots.getCategory());
        assertNotNull(slots.getSkuIds());
        assertEquals(Collections.emptyList(), slots.getSkuIds());
    }
}
