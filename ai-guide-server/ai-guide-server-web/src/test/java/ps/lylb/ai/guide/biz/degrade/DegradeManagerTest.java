package ps.lylb.ai.guide.biz.degrade;

import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.enums.DegradeLevelEnum;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 降级阶梯单测（只升不降 + 生成门禁）
 */
class DegradeManagerTest {

    @Test
    void startsAtNormal() {
        DegradeManager manager = new DegradeManager();
        assertTrue(manager.isGenerationAllowed());
        assertTrue(manager.isFactTalkAllowed());
    }

    @Test
    void onlyEscalates() {
        DegradeManager manager = new DegradeManager();
        manager.escalate(DegradeLevelEnum.L2_VERIFY_DEGRADE);
        assertEqualsLevel(DegradeLevelEnum.L2_VERIFY_DEGRADE, manager);
        // 尝试降级不生效（只升不降）
        manager.escalate(DegradeLevelEnum.L1_GENERATE_FALLBACK);
        assertEqualsLevel(DegradeLevelEnum.L2_VERIFY_DEGRADE, manager);
    }

    @Test
    void breakerBlocksGeneration() {
        DegradeManager manager = new DegradeManager();
        manager.escalate(DegradeLevelEnum.L3_VERIFY_BREAKER);
        assertFalse(manager.isGenerationAllowed());
    }

    @Test
    void verifyDegradeBlocksFactTalk() {
        DegradeManager manager = new DegradeManager();
        manager.escalate(DegradeLevelEnum.L2_VERIFY_DEGRADE);
        assertFalse(manager.isFactTalkAllowed());
        // L2 仍允许生成（少说但可说）
        assertTrue(manager.isGenerationAllowed());
    }

    private void assertEqualsLevel(DegradeLevelEnum expected, DegradeManager manager) {
        assertTrue(expected == manager.getCurrent(),
                () -> "expected=" + expected + " actual=" + manager.getCurrent());
    }
}
