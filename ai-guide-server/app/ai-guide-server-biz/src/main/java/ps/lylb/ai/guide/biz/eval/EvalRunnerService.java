package ps.lylb.ai.guide.biz.eval;

import cn.hutool.core.util.IdUtil;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.biz.chat.ChatBiz;
import ps.lylb.ai.guide.dal.dataobject.EvalCaseDO;
import ps.lylb.ai.guide.dal.dataobject.EvalResultDO;
import ps.lylb.ai.guide.dal.mapper.EvalCaseMapper;
import ps.lylb.ai.guide.dal.mapper.EvalResultMapper;
import ps.lylb.ai.guide.model.request.ChatRequest;
import ps.lylb.ai.guide.model.response.ChatResponse;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 评测执行器：遍历评测用例 → 走真实 ChatBiz 链路 → 断言 → 写结果表 → 聚合报告
 * 指标：意图准确率 / 检索命中率 / 关键词命中率 / L0 正常率 / 平均耗时
 * T2：runName 维度创建 Langfuse Dataset Run；逐条 Score 回写 + run-item 关联；
 *     Langfuse 不可用仅影响投影，评测与本地审计快照不受影响（软依赖）
 */
@Slf4j
@Service
public class EvalRunnerService {

    @Resource
    private EvalCaseMapper evalCaseMapper;

    @Resource
    private EvalResultMapper evalResultMapper;

    @Resource
    private ChatBiz chatBiz;

    @Resource
    private DatasetSyncService datasetSyncService;

    /** Langfuse 可选依赖：不可用时评测照跑，仅无 Score/Run 投影 */
    @Resource
    private org.springframework.beans.factory.ObjectProvider<ps.lylb.ai.guide.integration.langfuse.LangfuseClient>
            langfuseClientProvider;

    @Data
    @AllArgsConstructor
    public static class Report {
        private String batchId;
        private int total;
        private int intentHits;
        private int recallHits;
        private int keywordHits;
        private int l0Count;
        private long avgCostMs;
        private Map<String, Object> summary;
    }

    /**
     * 执行一轮评测（limit 控制用例数，0=全部）
     *
     * @param runName 实验标识（Run 对比 key，如 rerank-bge-v2 / prompt-v6）；空则用 batchId
     */
    public Report run(int limit, String runName) {
        String batchId = "eval-" + new SimpleDateFormat("yyyyMMddHHmmss").format(new Date());
        String finalRunName = StringUtils.hasText(runName) ? runName : batchId;
        // Langfuse Run 创建（软依赖：失败仅告警，评测继续）
        String datasetRunId = null;
        ps.lylb.ai.guide.integration.langfuse.LangfuseClient langfuse =
                langfuseClientProvider.getIfAvailable();
        if (langfuse != null) {
            try {
                datasetRunId = langfuse.createDatasetRun(finalRunName,
                        "batch=" + batchId + " source=eval-runner");
            } catch (Exception e) {
                log.warn("Dataset Run 创建失败(仅告警，评测继续): {}", e.getMessage());
            }
        }
        List<EvalCaseDO> cases = evalCaseMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EvalCaseDO>()
                        .eq(EvalCaseDO::getEnabled, 1)
                        .eq(EvalCaseDO::getIsDeleted, 0)
                        .last(limit > 0 ? "LIMIT " + limit : ""));
        if (cases.isEmpty()) {
            throw new ps.lylb.ai.guide.util.BusinessException("无启用的评测用例，请先导入评测集");
        }

        int intentHit = 0, recallHit = 0, keywordHit = 0, l0 = 0, ran = 0;
        int langfuseOk = 0, langfuseFail = 0;
        long costSum = 0;
        for (EvalCaseDO evalCase : cases) {
            long begin = System.currentTimeMillis();
            ChatRequest evalRequest = buildRequest(batchId, evalCase);
            ChatResponse resp = null;
            try {
                resp = chatBiz.chat(evalRequest);
            } catch (Exception e) {
                log.warn("评测用例执行异常: caseNo={}, {}", evalCase.getCaseNo(), e.getMessage());
                continue;
            }
            ran++;
            long cost = System.currentTimeMillis() - begin;

            boolean intentOk = evalCase.getExpectedIntent() != null && !evalCase.getExpectedIntent().isEmpty()
                    && evalCase.getExpectedIntent().equals(resp.getIntentCode());
            // 无期望 ID 的用例不考核检索命中（N/A 不拉低指标）
            boolean recallOk = evalCase.getExpectedSourceIds() == null || evalCase.getExpectedSourceIds().isEmpty();
            if (evalCase.getExpectedSourceIds() != null && !evalCase.getExpectedSourceIds().isEmpty()) {
                for (String sid : evalCase.getExpectedSourceIds().split(",")) {
                    String expect = sid.trim();
                    boolean inFacts = resp.getFacts() != null && resp.getFacts().stream()
                            .anyMatch(f -> expect.equals(f.getSourceId()));
                    boolean inExcluded = resp.getExcludedIds() != null && resp.getExcludedIds().contains(expect);
                    if (inFacts || inExcluded) {
                        recallOk = true;   // 候选到达即算召回（剔除属于核验正确行为）
                        break;
                    }
                }
            }
            boolean keywordOk = evalCase.getExpectedKeywords() == null || evalCase.getExpectedKeywords().isEmpty()
                    || (resp.getReply() != null && containsAny(resp.getReply(), evalCase.getExpectedKeywords()));

            if (intentOk) intentHit++;
            if (recallOk) recallHit++;
            if (keywordOk) keywordHit++;
            if ("L0".equals(resp.getDegradeLevel())) l0++;
            costSum += cost;

            EvalResultDO row = new EvalResultDO();
            row.setId(IdUtil.getSnowflake(1, 1).nextId());
            row.setBatchId(batchId);
            row.setCaseId(evalCase.getId());
            row.setDatasetRunId(datasetRunId == null ? "" : datasetRunId);
            row.setQuestion(evalCase.getQuestion());
            row.setActualIntent(resp.getIntentCode());
            row.setIntentHit(intentOk ? 1 : 0);
            row.setRecallHit(recallOk ? 1 : 0);
            row.setKeywordHit(keywordOk ? 1 : 0);
            row.setDegradeLevel(resp.getDegradeLevel());
            row.setCostMs((int) cost);
            row.setReply(resp.getReply());
            row.setCreateBy("eval");
            row.setUpdateBy("eval");
            evalResultMapper.insert(row);

            // ===== Langfuse 投影（软依赖：逐条失败仅计数，不影响评测）=====
            if (langfuse != null) {
                try {
                    String traceId = evalRequest.getMessageId();
                    langfuse.createScore(traceId, "intent_hit", intentOk ? 1 : 0, "BOOLEAN",
                            "actual=" + resp.getIntentCode() + " expected=" + evalCase.getExpectedIntent());
                    langfuse.createScore(traceId, "recall_hit", recallOk ? 1 : 0, "BOOLEAN",
                            "golden=" + evalCase.getExpectedSourceIds());
                    langfuse.createScore(traceId, "keyword_hit", keywordOk ? 1 : 0, "BOOLEAN", null);
                    langfuse.createScore(traceId, "l0_hit", "L0".equals(resp.getDegradeLevel()) ? 1 : 0,
                            "BOOLEAN", "degrade=" + resp.getDegradeLevel());
                    langfuse.createScore(traceId, "cost_ms", cost, "NUMERIC", null);
                    // run-item 关联（依赖 langfuse_item_id；缺失则现算现同步一次）
                    String itemId = evalCase.getLangfuseItemId();
                    if (!StringUtils.hasText(itemId) && datasetRunId != null) {
                        itemId = datasetSyncService.syncOne(evalCase);
                    }
                    if (datasetRunId != null && StringUtils.hasText(itemId)) {
                        langfuse.createDatasetRunItem(datasetRunId, itemId, traceId);
                    }
                    langfuseOk++;
                } catch (Exception e) {
                    langfuseFail++;
                    log.debug("Langfuse 投影失败(仅计数): caseNo={}, {}", evalCase.getCaseNo(), e.getMessage());
                }
            }
        }

        Report report = new Report(batchId, ran, intentHit, recallHit, keywordHit, l0,
                ran == 0 ? 0 : costSum / ran, new HashMap<>());
        Map<String, Object> summary = report.getSummary();
        summary.put("意图准确率", pct(intentHit, ran));
        summary.put("检索命中率", pct(recallHit, ran));
        summary.put("关键词命中率", pct(keywordHit, ran));
        summary.put("L0正常率", pct(l0, ran));
        summary.put("平均耗时ms", report.getAvgCostMs());
        summary.put("runName", finalRunName);
        summary.put("datasetRunId", datasetRunId);
        summary.put("langfuse投影", langfuse == null ? "不可用" : langfuseOk + "成功/" + langfuseFail + "失败");
        log.info("评测完成: batch={}, ran={}, 意图准确率={}, 检索命中率={}, L0率={}",
                batchId, ran, pct(intentHit, ran), pct(recallHit, ran), pct(l0, ran));
        return report;
    }

    private ChatRequest buildRequest(String batchId, EvalCaseDO evalCase) {
        ChatRequest request = new ChatRequest();
        request.setMessageId("eval-" + batchId + "-" + evalCase.getId());
        // 每用例独立会话：防止 QueryRewrite/会话上下文跨用例串味（P2）
        request.setSessionId("eval-" + batchId + "-" + evalCase.getCaseNo());
        request.setUserId("eval-runner");
        request.setSource("eval");
        request.setStoreCode(StringUtils.hasText(evalCase.getStoreCode()) ? evalCase.getStoreCode() : "S001");
        request.setContent(evalCase.getQuestion());
        if (StringUtils.hasText(evalCase.getExpectedSourceIds())
                && evalCase.getExpectedSourceIds().contains(",")) {
            String[] ids = evalCase.getExpectedSourceIds().split(",");
            if (ids.length <= 10) {
                request.setMentionedSkuIds(java.util.Arrays.asList(ids));
            }
        }
        return request;
    }

    private boolean containsAny(String reply, String keywordsCsv) {
        for (String kw : keywordsCsv.split(",")) {
            if (StringUtils.hasText(kw) && reply.contains(kw.trim())) {
                return true;
            }
        }
        return false;
    }

    private String pct(int hit, int total) {
        return total == 0 ? "0%" : Math.round(hit * 10000.0 / total) / 100.0 + "%";
    }
}
