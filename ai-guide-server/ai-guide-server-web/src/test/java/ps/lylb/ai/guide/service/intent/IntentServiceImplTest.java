package ps.lylb.ai.guide.service.intent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.enums.IntentEnum;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.response.IntentConfigVO;
import ps.lylb.ai.guide.service.intent.impl.IntentServiceImpl;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 意图分类单测（R1：零 LLM，规则+词典）
 */
class IntentServiceImplTest {

    private IntentServiceImpl intentService;

    @BeforeEach
    void setUp() {
        intentService = new IntentServiceImpl();
        // 单测走纯规则路径（NLP 关闭）
        ps.lylb.ai.guide.integration.config.NlpProperties nlpProperties =
                new ps.lylb.ai.guide.integration.config.NlpProperties();
        org.springframework.test.util.ReflectionTestUtils.setField(intentService, "nlpProperties", nlpProperties);
    }

    private List<IntentConfigVO> seedConfigs() {
        List<IntentConfigVO> configs = new ArrayList<>();
        configs.add(config("GREETING", "你好;您好;在吗", 100, "A"));
        configs.add(config("PRICE_CONSULT", "多少钱;价格;几折", 120, "C"));
        configs.add(config("STOCK_CONSULT", "有货吗;还有吗;缺货", 120, "C"));
        configs.add(config("ACTIVITY_CONSULT", "活动;满减;优惠券", 120, "C"));
        configs.add(config("PRODUCT_RECOMMEND", "推荐;有什么;哪个好", 60, "B"));
        return configs;
    }

    private IntentConfigVO config(String code, String keywords, int priority, String grade) {
        IntentConfigVO vo = new IntentConfigVO();
        vo.setIntentCode(code);
        vo.setKeywords(keywords);
        vo.setPriority(priority);
        vo.setDefaultGrade(grade);
        vo.setEnabled(1);
        return vo;
    }

    @Test
    void priceIntentHit() {
        IntentResult result = intentService.classify("这款面霜多少钱", seedConfigs());
        assertEquals(IntentEnum.PRICE_CONSULT.getCode(), result.getIntentCode());
        assertFalse(result.getFallback());
    }

    @Test
    void stockIntentHit() {
        IntentResult result = intentService.classify("P001还有吗", seedConfigs());
        assertEquals(IntentEnum.STOCK_CONSULT.getCode(), result.getIntentCode());
    }

    @Test
    void recommendIntentHit() {
        IntentResult result = intentService.classify("推荐一款保湿面霜", seedConfigs());
        assertEquals(IntentEnum.PRODUCT_RECOMMEND.getCode(), result.getIntentCode());
    }

    @Test
    void fallbackWhenNoHit() {
        IntentResult result = intentService.classify("今天天气如何", seedConfigs());
        assertEquals(IntentEnum.CHAT_CHITCHAT.getCode(), result.getIntentCode());
        assertTrue(result.getFallback());
    }

    @Test
    void fallbackWhenEmptyContent() {
        IntentResult result = intentService.classify("", seedConfigs());
        assertTrue(result.getFallback());
    }

    @Test
    void samePriorityLongerKeywordWins() {
        // "价格" 与 "多少钱" 同级，"价格是多少" 命中更具体词典
        IntentResult result = intentService.classify("价格是多少", seedConfigs());
        assertEquals(IntentEnum.PRICE_CONSULT.getCode(), result.getIntentCode());
    }
}
