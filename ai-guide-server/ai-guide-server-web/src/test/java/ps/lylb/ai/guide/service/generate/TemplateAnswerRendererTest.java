package ps.lylb.ai.guide.service.generate;

import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.service.generate.impl.TemplateAnswerRendererImpl;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 模板话术渲染单测（facts 直接渲染，缺字段整行省略，disclaimer 必附）
 */
class TemplateAnswerRendererTest {

    private final TemplateAnswerRendererImpl renderer = new TemplateAnswerRendererImpl();

    private FactsPackage sampleFacts() {
        FactsPackage facts = new FactsPackage();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", "焕活保湿面霜");
        fields.put("brand", "泊蕊");
        fields.put("price", "259.00");
        fields.put("stock_quantity", "15");
        facts.addItem(FactItem.builder().sourceId("P001").sourceType("SKU")
                .fields(fields).status("OK").snapshotAt(System.currentTimeMillis()).build());
        facts.setAnswerGround(renderer.applyPlaceholders("${fact_lines}", facts));
        facts.setDisclaimer("（价格与库存以门店实时为准）");
        return facts;
    }

    @Test
    void rendersTemplateWithFacts() {
        String reply = renderer.renderFromTemplate(
                "为您整理如下：\n${answer_ground}\n${disclaimer}", sampleFacts());
        assertTrue(reply.contains("焕活保湿面霜"));
        assertTrue(reply.contains("259.00"));
    }

    @Test
    void factCardContainsSnapshotTime() {
        String card = renderer.renderFactCard(null, sampleFacts());
        assertTrue(card.contains("核实于"));
        assertTrue(card.contains("焕活保湿面霜"));
    }

    @Test
    void emptyFactsFallBackText() {
        FactsPackage empty = new FactsPackage();
        String card = renderer.renderFactCard(null, empty);
        assertTrue(card.contains("暂无可确认的信息"));
        assertFalse(card.contains("null"));
    }

    @Test
    void placeholderReplaced() {
        String result = renderer.applyPlaceholders("标题：${titles}", sampleFacts());
        assertTrue(result.contains("标题：焕活保湿面霜"));
    }
}
