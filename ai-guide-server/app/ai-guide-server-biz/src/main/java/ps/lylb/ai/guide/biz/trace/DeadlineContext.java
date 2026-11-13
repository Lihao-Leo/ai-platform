package ps.lylb.ai.guide.biz.trace;

import lombok.Getter;

/**
 * 端到端 deadline 上下文（性能预算级联）
 * 默认总预算 1700ms；每阶段行动前检查剩余额度：
 * - L3.5 补检索：剩余不足 400ms 停止补检
 * - L4 生成：按剩余额度收敛
 */
public final class DeadlineContext {

    /** 补检索停止阈值：剩余预算不足 400ms 即停止补检 */
    public static final long MIN_SUPPLEMENT_REMAINING_MS = 400;

    private final long deadlineAt;

    @Getter
    private final long totalBudgetMs;

    private DeadlineContext(long totalBudgetMs) {
        this.totalBudgetMs = totalBudgetMs;
        this.deadlineAt = System.currentTimeMillis() + totalBudgetMs;
    }

    public static DeadlineContext start(long totalBudgetMs) {
        return new DeadlineContext(totalBudgetMs);
    }

    /** 剩余预算(ms)，可为负 */
    public long remainingMs() {
        return deadlineAt - System.currentTimeMillis();
    }

    /** 是否已超时 */
    public boolean expired() {
        return remainingMs() <= 0;
    }
}
