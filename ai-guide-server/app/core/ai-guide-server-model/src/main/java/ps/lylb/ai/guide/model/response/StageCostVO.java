package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;
import java.util.Map;

/**
 * 链路 stage 耗时（P95 观测与超预算告警数据源）
 */
@Data
public class StageCostVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 阶段编码：L1/L2/L3/L3.5/L4/GOVERN/AUDIT */
    private String stage;

    /** 耗时(ms) */
    private long costMs;

    /** 该阶段性能预算(ms) */
    private long budgetMs;

    /** 是否超预算 */
    private boolean overBudget;

    /** 阶段开始时间（epoch ms，Langfuse span startTime） */
    private long beginTime;

    /** 阶段结束时间（epoch ms，Langfuse span endTime） */
    private long endTime;

    /** 阶段业务数据（候选数/核验结果等，Langfuse span metadata） */
    private Map<String, Object> businessData;

    public StageCostVO() {
    }

    public StageCostVO(String stage, long costMs, long budgetMs) {
        this.stage = stage;
        this.costMs = costMs;
        this.budgetMs = budgetMs;
        this.beginTime = System.currentTimeMillis();
        this.endTime = this.beginTime + costMs;
        this.overBudget = budgetMs > 0 && costMs > budgetMs;
    }

    public StageCostVO(String stage, long costMs, long budgetMs,
                       long beginTime, long endTime, Map<String, Object> businessData) {
        this.stage = stage;
        this.costMs = costMs;
        this.budgetMs = budgetMs;
        this.beginTime = beginTime;
        this.endTime = endTime;
        this.businessData = businessData;
        this.overBudget = budgetMs > 0 && costMs > budgetMs;
    }
}
