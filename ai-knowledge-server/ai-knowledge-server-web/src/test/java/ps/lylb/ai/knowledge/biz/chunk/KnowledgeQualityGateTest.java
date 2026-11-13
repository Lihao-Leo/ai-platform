package ps.lylb.ai.knowledge.biz.chunk;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据质量门禁单测（行数波动 ±30% / 空块率 50%）
 */
class KnowledgeQualityGateTest {

    private final KnowledgeQualityGate gate = new KnowledgeQualityGate();

    @Test
    void rowCountWithinThresholdPasses() {
        assertTrue(gate.checkRowCount(1L, 1000, 1100).isPassed());
        assertTrue(gate.checkRowCount(1L, 1000, 700).isPassed());
    }

    @Test
    void rowCountOverThresholdBreaks() {
        assertFalse(gate.checkRowCount(1L, 1000, 1400).isPassed());
        assertFalse(gate.checkRowCount(1L, 1000, 600).isPassed());
    }

    @Test
    void firstSyncSkipsRowCheck() {
        assertTrue(gate.checkRowCount(1L, 0, 100).isPassed());
        assertTrue(gate.checkRowCount(1L, null, 100).isPassed());
    }

    @Test
    void blankRateOverHalfBreaks() {
        assertTrue(gate.checkBlankRate(1L, 100, 40).isPassed());
        assertFalse(gate.checkBlankRate(1L, 100, 60).isPassed());
        assertFalse(gate.checkBlankRate(1L, 10, 9).isPassed());
    }

    @Test
    void emptyDataPassesBlankCheck() {
        assertTrue(gate.checkBlankRate(1L, 0, 0).isPassed());
    }
}
