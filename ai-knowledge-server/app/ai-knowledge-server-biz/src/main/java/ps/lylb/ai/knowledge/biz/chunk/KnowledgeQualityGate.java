package ps.lylb.ai.knowledge.biz.chunk;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 数据质量门禁（同步前置熔断）
 * - 行数环比波动 >±30%：疑似源表异常或 SQL 变更（方案门禁表）
 * - 模板渲染空字段率 >50%：源数据异常
 * - 枚举值域：告警不熔断（在 KoMetadataParser）
 */
@Slf4j
@Component
public class KnowledgeQualityGate {

    private static final BigDecimal ROW_CHANGE_THRESHOLD = new BigDecimal("0.30");
    private static final BigDecimal BLANK_RATE_THRESHOLD = new BigDecimal("0.50");

    @Data
    @AllArgsConstructor
    public static class GateResult {
        private boolean passed;
        private String reason;
    }

    /**
     * 行数环比波动检查（lastRowCount=0 视为首次同步，不熔断）
     */
    public GateResult checkRowCount(Long configId, Integer lastRowCount, int currentCount) {
        if (lastRowCount == null || lastRowCount <= 0 || currentCount <= 0) {
            return new GateResult(true, "首次同步或空数据，跳过波动检查");
        }
        BigDecimal change = new BigDecimal(Math.abs(currentCount - lastRowCount))
                .divide(new BigDecimal(lastRowCount), 4, RoundingMode.HALF_UP);
        if (change.compareTo(ROW_CHANGE_THRESHOLD) > 0) {
            String reason = String.format("行数环比波动超±30%%: last=%d current=%d change=%s%%",
                    lastRowCount, currentCount, change.multiply(new BigDecimal(100)));
            log.error("[质量门禁-熔断] configId={}, {}", configId, reason);
            return new GateResult(false, reason);
        }
        return new GateResult(true, "");
    }

    /**
     * 模板渲染空块率检查（行级累计）
     */
    public GateResult checkBlankRate(Long configId, int totalRows, int blankRows) {
        if (totalRows <= 0) {
            return new GateResult(true, "");
        }
        BigDecimal rate = new BigDecimal(blankRows)
                .divide(new BigDecimal(totalRows), 4, RoundingMode.HALF_UP);
        if (rate.compareTo(BLANK_RATE_THRESHOLD) > 0) {
            String reason = String.format("渲染空块率超50%%: total=%d blank=%d rate=%s%%",
                    totalRows, blankRows, rate.multiply(new BigDecimal(100)));
            log.error("[质量门禁-熔断] configId={}, {}", configId, reason);
            return new GateResult(false, reason);
        }
        return new GateResult(true, "");
    }
}
