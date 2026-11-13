package ps.lylb.ai.guide.biz.trace;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import ps.lylb.ai.guide.model.constants.StageConstants;
import ps.lylb.ai.guide.model.response.StageCostVO;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Stage 埋点器
 * 每阶段一行结构化日志（R1 trace 断言 / P95 分解 / bad case 归因的数据源），
 * 并收集进响应体 stages 供观测。
 */
@Slf4j
public class StageTracer {

    @Getter
    private final List<StageCostVO> stages = new ArrayList<>();

    private final DeadlineContext deadline;

    public StageTracer(DeadlineContext deadline) {
        this.deadline = deadline;
    }

    /**
     * 执行一个 stage 并记录耗时与超预算告警
     */
    public <T> T trace(String stage, long budgetMs, java.util.function.Supplier<T> supplier) {
        long begin = System.currentTimeMillis();
        try {
            return supplier.get();
        } finally {
            long cost = System.currentTimeMillis() - begin;
            StageCostVO vo = new StageCostVO(stage, cost, budgetMs);
            stages.add(vo);
            log.info("TRACE_STAGE stage={} costMs={} budgetMs={} overBudget={} remainingMs={}",
                    stage, cost, budgetMs, vo.isOverBudget(), deadline == null ? -1 : deadline.remainingMs());
        }
    }

    /**
     * 对无返回值 stage 的重载
     */
    public void trace(String stage, long budgetMs, Runnable runnable) {
        trace(stage, budgetMs, () -> {
            runnable.run();
            return null;
        });
    }

    /**
     * 手动记录（跨对象分段计时时使用）
     */
    public void record(String stage, long budgetMs, long costMs) {
        record(stage, budgetMs, costMs, null);
    }

    /**
     * 手动记录（带阶段业务数据：评测分阶段断言与 Langfuse span metadata 的数据源）
     */
    public void record(String stage, long budgetMs, long costMs, java.util.Map<String, Object> bizData) {
        StageCostVO vo = new StageCostVO(stage, costMs, budgetMs);
        vo.setBusinessData(bizData);
        stages.add(vo);
        log.info("TRACE_STAGE stage={} costMs={} budgetMs={} overBudget={}",
                stage, costMs, budgetMs, vo.isOverBudget());
    }

    /**
     * 执行一个 stage 并记录耗时与业务数据（bizData 供执行后填充结果字段）
     */
    public <T> T trace(String stage, long budgetMs, java.util.Map<String, Object> bizData,
                       java.util.function.Supplier<T> supplier) {
        long begin = System.currentTimeMillis();
        try {
            return supplier.get();
        } finally {
            long cost = System.currentTimeMillis() - begin;
            StageCostVO vo = new StageCostVO(stage, cost, budgetMs);
            vo.setBusinessData(bizData);
            stages.add(vo);
            log.info("TRACE_STAGE stage={} costMs={} budgetMs={} overBudget={} remainingMs={}",
                    stage, cost, budgetMs, vo.isOverBudget(), deadline == null ? -1 : deadline.remainingMs());
        }
    }

    public List<StageCostVO> snapshot() {
        return Collections.unmodifiableList(stages);
    }
}
