package ps.lylb.ai.guide.biz.eval;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.dal.dataobject.EvalCaseDO;
import ps.lylb.ai.guide.dal.dataobject.EvalResultDO;
import ps.lylb.ai.guide.dal.mapper.EvalCaseMapper;
import ps.lylb.ai.guide.dal.mapper.EvalResultMapper;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 回归门禁（T2）：对比 candidate 批次 vs baseline 批次的分维度指标，输出 PASS/BLOCK/WARN
 * 数据源：本地 ews_ai_eval_result（与回写 Langfuse 的 Score 同源，本地聚合更快且离线可用）
 * 门禁阈值（技术方案 §5.3 建议值）：意图/召回相对基线回退 >2pp 或绝对值破线即 BLOCK
 */
@Slf4j
@Service
public class EvalGateService {

    /** 绝对阈值（低于即 BLOCK；意图/召回/L0 以百分数计） */
    private static final double ABS_INTENT = 95.0;
    private static final double ABS_RECALL = 90.0;

    /** 相对基线最大允许回退（百分点） */
    private static final double MAX_REGRESSION_PP = 2.0;

    @Resource
    private EvalResultMapper evalResultMapper;

    @Resource
    private EvalCaseMapper evalCaseMapper;

    /**
     * 回归对比
     *
     * @param candidateBatch 候选批次 batchId
     * @param baselineBatch  基线批次 batchId
     * @return {verdict, comparisons, regressedCases}
     */
    public Map<String, Object> regression(String candidateBatch, String baselineBatch) {
        Map<String, List<EvalResultDO>> cand = loadByBatch(candidateBatch);
        Map<String, List<EvalResultDO>> base = loadByBatch(baselineBatch);
        if (cand.isEmpty()) {
            throw new BusinessException("候选批次无结果: " + candidateBatch);
        }
        if (base.isEmpty()) {
            throw new BusinessException("基线批次无结果: " + baselineBatch);
        }

        List<Map<String, Object>> comparisons = new ArrayList<>();
        List<String> regressedCases = new ArrayList<>();
        String verdict = "PASS";

        // 按 category × 指标 对比（意图/召回）
        for (String category : cand.keySet()) {
            List<EvalResultDO> candRows = cand.get(category);
            List<EvalResultDO> baseRows = base.getOrDefault(category, candRows);
            double candIntent = pct(candRows, EvalResultDO::getIntentHit);
            double baseIntent = pct(baseRows, EvalResultDO::getIntentHit);
            double candRecall = pct(candRows, EvalResultDO::getRecallHit);
            double baseRecall = pct(baseRows, EvalResultDO::getRecallHit);

            Map<String, Object> intentRow = row(category, "intent_hit", baseIntent, candIntent);
            Map<String, Object> recallRow = row(category, "recall_hit", baseRecall, candRecall);
            comparisons.add(intentRow);
            comparisons.add(recallRow);

            if (!pass(intentRow, category, candRows)) {
                verdict = "BLOCK";
                collectRegressed(candRows, category, "intent_hit", regressedCases);
            }
            if (!pass(recallRow, category, candRows)) {
                verdict = "BLOCK";
                collectRegressed(candRows, category, "recall_hit", regressedCases);
            }
        }
        if ("PASS".equals(verdict) && !comparisons.isEmpty()) {
            verdict = "PASS";
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("candidate", candidateBatch);
        result.put("baseline", baselineBatch);
        result.put("verdict", verdict);
        result.put("comparisons", comparisons);
        result.put("regressedCases", regressedCases.size() > 20 ? regressedCases.subList(0, 20) : regressedCases);
        return result;
    }

    /** category → rows（join eval_case 取 category） */
    private Map<String, List<EvalResultDO>> loadByBatch(String batchId) {
        List<EvalResultDO> rows = evalResultMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EvalResultDO>()
                        .eq(EvalResultDO::getBatchId, batchId)
                        .eq(EvalResultDO::getIsDeleted, 0));
        if (rows.isEmpty()) {
            return new HashMap<>();
        }
        Map<Long, String> categoryByCase = evalCaseMapper.selectBatchIds(
                        rows.stream().map(EvalResultDO::getCaseId).distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(EvalCaseDO::getId, c ->
                        c.getCategory() == null ? "unknown" : c.getCategory()));
        return rows.stream().collect(Collectors.groupingBy(r ->
                categoryByCase.getOrDefault(r.getCaseId(), "unknown")));
    }

    private double pct(List<EvalResultDO> rows, java.util.function.ToIntFunction<EvalResultDO> hit) {
        if (rows == null || rows.isEmpty()) {
            return 0;
        }
        return Math.round(rows.stream().mapToInt(hit).sum() * 10000.0 / rows.size()) / 100.0;
    }

    private Map<String, Object> row(String category, String metric, double baseline, double candidate) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("category", category);
        m.put("metric", metric);
        m.put("baseline", round1(baseline));
        m.put("candidate", round1(candidate));
        m.put("delta", round1(candidate - baseline));
        return m;
    }

    /** 门禁判定：绝对破线 或 相对基线回退超限 */
    private boolean pass(Map<String, Object> row, String category, List<EvalResultDO> candRows) {
        double candidate = (Double) row.get("candidate");
        double baseline = (Double) row.get("baseline");
        String metric = (String) row.get("metric");
        // 意图：绝对值破线即 BLOCK（intent 全量口径）
        if ("intent_hit".equals(metric) && candidate < ABS_INTENT) {
            return false;
        }
        // 检索：仅考核带 golden 的 retrieval/e2e 类目绝对值
        if ("recall_hit".equals(metric)
                && ("retrieval".equals(category) || "e2e".equals(category))
                && candidate < ABS_RECALL) {
            return false;
        }
        // 相对回退
        return candidate >= baseline - MAX_REGRESSION_PP;
    }

    private void collectRegressed(List<EvalResultDO> rows, String category, String metric,
                                  List<String> out) {
        for (EvalResultDO r : rows) {
            boolean bad = "intent_hit".equals(metric) ? r.getIntentHit() == 0 : r.getRecallHit() == 0;
            if (bad) {
                out.add(String.format("[%s] %s | 实际意图=%s 降级=%s",
                        category, trim(r.getQuestion(), 40), r.getActualIntent(), r.getDegradeLevel()));
            }
        }
    }

    private String trim(String s, int n) {
        if (s == null) {
            return "";
        }
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
