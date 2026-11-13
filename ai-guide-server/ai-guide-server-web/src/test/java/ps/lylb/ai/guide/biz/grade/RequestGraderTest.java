package ps.lylb.ai.guide.biz.grade;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;
import ps.lylb.ai.guide.model.enums.GradeEnum;
import ps.lylb.ai.guide.model.grade.GradeResult;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.model.response.RouteRuleVO;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/**
 * 分级引擎单测（first-match-wins，priority 降序）
 */
class RequestGraderTest {

    private RequestGrader grader;

    private RuleCacheManager ruleCacheManager;

    @BeforeEach
    void setUp() {
        ruleCacheManager = Mockito.mock(RuleCacheManager.class);
        grader = new RequestGrader();
        // 反射注入 ruleCacheManager
        org.springframework.test.util.ReflectionTestUtils.setField(grader, "ruleCacheManager", ruleCacheManager);
    }

    private RouteRuleVO rule(String name, String matchType, String matchValue, String grade, int priority) {
        RouteRuleVO vo = new RouteRuleVO();
        vo.setId(1L);
        vo.setRuleName(name);
        vo.setMatchType(matchType);
        vo.setMatchValue(matchValue);
        vo.setTargetGrade(grade);
        vo.setPriority(priority);
        vo.setEnabled(1);
        return vo;
    }

    @Test
    void mentionedSkuGradesC() {
        when(ruleCacheManager.getRouteRules()).thenReturn(Collections.singletonList(
                rule("点名SKU", "SLOT", "mentionedSkuIds", "C", 1000)));
        SlotResult slots = SlotResult.builder().skuIds(Arrays.asList("P001")).build();
        GradeResult result = grader.grade("这款怎么样", intent("PRODUCT_CONSULT"), slots);
        assertEquals(GradeEnum.C.getCode(), result.getGrade());
    }

    @Test
    void keywordGradesC() {
        when(ruleCacheManager.getRouteRules()).thenReturn(Collections.singletonList(
                rule("动态事实", "KEYWORD", "多少钱|有货", "C", 900)));
        GradeResult result = grader.grade("这个多少钱", intent("PRODUCT_CONSULT"), new SlotResult());
        assertEquals(GradeEnum.C.getCode(), result.getGrade());
    }

    @Test
    void intentRuleGrades() {
        when(ruleCacheManager.getRouteRules()).thenReturn(Arrays.asList(
                rule("推荐意图", "INTENT", "PRODUCT_RECOMMEND", "B", 700),
                rule("价格意图", "INTENT", "PRICE_CONSULT", "C", 800)));
        GradeResult result = grader.grade("随便看看", intent("PRODUCT_RECOMMEND"), new SlotResult());
        assertEquals(GradeEnum.B.getCode(), result.getGrade());
    }

    @Test
    void fallbackToIntentDefaultWhenNoRule() {
        when(ruleCacheManager.getRouteRules()).thenReturn(Collections.emptyList());
        GradeResult result = grader.grade("随便看看", intent("PRODUCT_RECOMMEND"), new SlotResult());
        assertEquals(GradeEnum.B.getCode(), result.getGrade());
    }

    @Test
    void highPriorityWins() {
        // SLOT(1000) 优先于 KEYWORD(900)：即使关键词也命中，点名 SKU 规则先生效
        when(ruleCacheManager.getRouteRules()).thenReturn(Arrays.asList(
                rule("点名SKU", "SLOT", "mentionedSkuIds", "C", 1000),
                rule("寒暄直答", "KEYWORD", "你好", "A", 10)));
        SlotResult slots = SlotResult.builder().skuIds(Arrays.asList("P001")).build();
        GradeResult result = grader.grade("你好，P001多少钱", intent("PRICE_CONSULT"), slots);
        assertEquals(GradeEnum.C.getCode(), result.getGrade());
    }

    private IntentResult intent(String code) {
        IntentResult intent = new IntentResult();
        intent.setIntentCode(code);
        return intent;
    }
}
