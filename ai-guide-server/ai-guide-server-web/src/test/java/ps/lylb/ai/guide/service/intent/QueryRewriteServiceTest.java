package ps.lylb.ai.guide.service.intent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.session.SessionContext;
import ps.lylb.ai.guide.service.intent.impl.QueryRewriteServiceImpl;
import ps.lylb.ai.guide.util.JsonUtil;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 多轮指代改写单测（规则版）
 */
class QueryRewriteServiceTest {

    private QueryRewriteServiceImpl rewriteService;

    @BeforeEach
    void setUp() {
        rewriteService = new QueryRewriteServiceImpl();
        // 单测走规则降级路径（LLM 关闭）
        ps.lylb.ai.guide.integration.config.RewriteProperties props =
                new ps.lylb.ai.guide.integration.config.RewriteProperties();
        org.springframework.test.util.ReflectionTestUtils.setField(rewriteService, "rewriteProperties", props);
    }

    @Test
    void deixisDetected() {
        assertTrue(rewriteService.hasDeixis("那个有货吗"));
        assertTrue(rewriteService.hasDeixis("另一款呢"));
        assertFalse(rewriteService.hasDeixis("P001多少钱"));
    }

    @Test
    void rewriteWithSession() {
        SessionContext session = new SessionContext();
        session.setLastSlotsJson(JsonUtil.toJson(ps.lylb.ai.guide.model.intent.SlotResult.builder().category("面霜").build()));
        session.setLastReferIds(Arrays.asList("P001"));
        String rewritten = rewriteService.rewrite("那个有货吗", session);
        assertTrue(rewritten.contains("面霜"));
        assertTrue(rewritten.contains("P001"));
    }

    @Test
    void noRewriteWithoutSession() {
        String rewritten = rewriteService.rewrite("那个有货吗", new SessionContext());
        assertEquals("那个有货吗", rewritten);
    }

    @Test
    void noRewriteWithoutDeixis() {
        String rewritten = rewriteService.rewrite("P001多少钱", null);
        assertEquals("P001多少钱", rewritten);
    }
}
