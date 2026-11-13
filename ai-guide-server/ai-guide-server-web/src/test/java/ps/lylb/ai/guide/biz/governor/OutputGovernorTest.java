package ps.lylb.ai.guide.biz.governor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.facts.ExcludedItem;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.retrieve.Candidate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输出治理单测（R4 输出侧门禁）：数值溯源 / forbidden_topics / excluded 禁提
 */
class OutputGovernorTest {

    private final OutputGovernor governor = new OutputGovernor();
    private final NumericExtractor extractor = new NumericExtractor();

    @BeforeEach
    void setUp() {
        org.springframework.test.util.ReflectionTestUtils.setField(
                governor, "numericExtractor", extractor);
    }

    private FactsPackage factsWithPrice(String price) {
        FactsPackage facts = new FactsPackage();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", "焕活保湿面霜");
        fields.put("price", price);
        fields.put("stock_quantity", "15");
        facts.addItem(FactItem.builder().sourceId("P001").sourceType("SKU")
                .fields(fields).status("OK").snapshotAt(System.currentTimeMillis()).build());
        return facts;
    }

    @Test
    void priceFromFactsPasses() {
        OutputGovernor.GovernResult result = governor.check(
                "焕活保湿面霜现在价格259.00元哦", factsWithPrice("259.00"), new ArrayList<>());
        assertTrue(result.isPassed(), () -> "violations=" + result.getViolations());
    }

    @Test
    void priceWithoutSourceBlocked() {
        // 编造价格（无事实来源）必须拦截
        OutputGovernor.GovernResult result = governor.check(
                "现在只要129.9元！", factsWithPrice("259.00"), new ArrayList<>());
        assertFalse(result.isPassed());
        assertTrue(result.getViolations().stream().anyMatch(v -> v.contains("无事实来源")));
    }

    @Test
    void forbiddenPriceTopicBlocked() {
        FactsPackage facts = factsWithPrice("259.00");
        facts.getForbiddenTopics().add("价格");
        // 价格被禁提时，任何价格表述都拦截
        OutputGovernor.GovernResult result = governor.check(
                "价格259元", facts, new ArrayList<>());
        assertFalse(result.isPassed());
    }

    @Test
    void excludedItemBlocked() {
        FactsPackage facts = factsWithPrice("259.00");
        facts.addExcluded(new ExcludedItem("P003", "SKU", "OFF_SHELF", "已下架"));
        ArrayList<Candidate> candidates = new ArrayList<>();
        candidates.add(Candidate.builder().sourceId("P003").sourceType("SKU")
                .score(1.0).snippet("清透防晒乳").build());

        OutputGovernor.GovernResult byId = governor.check("P003 也不错哦", facts, candidates);
        assertFalse(byId.isPassed());
        OutputGovernor.GovernResult byTitle = governor.check("清透防晒乳很好用", facts, candidates);
        assertFalse(byTitle.isPassed());
    }

    @Test
    void emptyReplyBlocked() {
        OutputGovernor.GovernResult result = governor.check("", factsWithPrice("259.00"), new ArrayList<>());
        assertFalse(result.isPassed());
    }

    @Test
    void retryEnabledFlagDefault() {
        assertTrue(governor.isRetryEnabled());
    }

    @Test
    void numericExtractorParses() {
        assertEquals(Arrays.asList(
                        new BigDecimal("129.9").stripTrailingZeros(),
                        new BigDecimal("259").stripTrailingZeros()),
                extractor.extractPrices("现价129.9元，原价259元"));
        assertEquals(1, extractor.extractPrices("¥259.9").size());
        assertTrue(extractor.extractPrices("没有任何数字").isEmpty());
    }
}
