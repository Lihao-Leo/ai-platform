package ps.lylb.ai.guide.biz.eval;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.dal.dataobject.EvalCaseDO;
import ps.lylb.ai.guide.dal.dataobject.EvalCandidateDO;
import ps.lylb.ai.guide.dal.dataobject.FeedbackDO;
import ps.lylb.ai.guide.dal.dataobject.TraceLogDO;
import ps.lylb.ai.guide.dal.mapper.EvalCandidateMapper;
import ps.lylb.ai.guide.dal.mapper.TraceLogMapper;
import ps.lylb.ai.guide.dal.mapper.EvalCaseMapper;
import ps.lylb.ai.guide.dal.mapper.FeedbackMapper;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 线上 trace 采集器（本地 ews_ai_trace_log → 评测候选池）
 * 采样策略 OR 并集（任一命中即入池；RANDOM 仅对未命中任何策略的流量生效）：
 * - DEGRADED           降级/异常（degradeLevel != L0）
 * - SLOW               超时/慢查询（latency > slow-threshold-ms）
 * - MULTI_TURN         多轮会话（同 session 请求 ≥ multi-turn-min）
 * - NEGATIVE_FEEDBACK  用户差评（feedback=1，窗口内 ews_ai_feedback）
 * - RANDOM             随机抽查（每日流量兜底）
 * 评测自产流量（source=eval / session=eval-*）恒排除，防止评测集自我污染。
 * 采集入 ews_ai_eval_candidate 候选池（trace_id 去重），人工采纳后转正为评测用例（主数据）。
 */
@Slf4j
@Service
public class EvalCollectorService {

    @Resource
    private EvalCandidateMapper candidateMapper;

    @Resource
    private TraceLogMapper traceLogMapper;

    @Resource
    private EvalCaseMapper evalCaseMapper;

    @Resource
    private FeedbackMapper feedbackMapper;

    @Value("${eval.collect.random-n:10}")
    private int randomN;

    @Value("${eval.collect.slow-threshold-ms:3000}")
    private int slowThresholdMs;

    @Value("${eval.collect.multi-turn-min:3}")
    private int multiTurnMin;

    @Value("${eval.collect.random-enabled:true}")
    private boolean randomEnabled;

    @Value("${eval.collect.negative-enabled:true}")
    private boolean negativeEnabled;

    @Value("${eval.collect.negative-window-days:7}")
    private int negativeWindowDays;

    /** 每日定时采集（凌晨 3:30，错开同步窗口）；可经 /eval/collect 手动触发 */
    @Scheduled(cron = "${eval.collect.cron:0 30 3 * * *}")
    public void scheduledCollect() {
        try {
            Map<String, Object> result = collect("AUTO", randomN, true, true, true,
                    negativeEnabled, randomEnabled);
            log.info("定时采集完成: {}", result);
        } catch (Exception e) {
            log.error("定时采集失败(仅告警): {}", e.getMessage());
        }
    }

    /**
     * 手动/定时采集入口
     *
     * @param trigger       触发来源（AUTO/MANUAL）
     * @param randomN       随机采样条数百分比
     * @param degraded      采集降级/异常 trace
     * @param slow          采集慢查询 trace
     * @param multiTurn     采集多轮会话 trace
     * @param negative      采集差评 trace（ews_ai_feedback 窗口内）
     * @param randomEnabled 是否启用随机抽查兜底
     * @return {fetched, collected, skipped}
     */
    public Map<String, Object> collect(String trigger, int randomN, boolean degraded,
                                       boolean slow, boolean multiTurn, boolean negative,
                                       boolean randomEnabled) {
        int collected = 0;
        int skipped = 0;
        int fetched;
        Set<String> seenTraceIds = new HashSet<>();
        Random random = new Random();

        // 差评 trace（窗口内 rating=1）；差评优先级最高，直接入池
        Set<String> badTraceIds = negative ? loadBadTraceIds() : new HashSet<>();

        // 数据源：本地 ews_ai_trace_log；策略间 OR 并集（SQL 层过滤），评测自产流量恒排除
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<TraceLogDO> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 1000);
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TraceLogDO> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TraceLogDO>()
                        .ne(TraceLogDO::getSource, "eval")
                        .notLike(TraceLogDO::getSessionId, "eval-%")
                        .orderByDesc(TraceLogDO::getCreateTime);
        boolean strategyEnabled = degraded || slow || multiTurn || !badTraceIds.isEmpty();
        if (strategyEnabled) {
            wrapper.and(w -> {
                boolean first = true;
                if (degraded) {
                    w.ne(TraceLogDO::getDegradeLevel, "L0");
                    first = false;
                }
                if (slow) {
                    if (!first) {
                        w.or();
                    }
                    w.ge(TraceLogDO::getLatencyMs, slowThresholdMs);
                    first = false;
                }
                if (multiTurn) {
                    if (!first) {
                        w.or();
                    }
                    w.ge(TraceLogDO::getTurnCount, multiTurnMin);
                    first = false;
                }
                if (!badTraceIds.isEmpty()) {
                    if (!first) {
                        w.or();
                    }
                    w.in(TraceLogDO::getTraceId, badTraceIds);
                }
            });
        }
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<TraceLogDO> tracePage =
                traceLogMapper.selectPage(page, wrapper);
        fetched = tracePage.getRecords().size();

        for (TraceLogDO trace : tracePage.getRecords()) {
            String traceId = trace.getTraceId();
            if (traceId == null || !seenTraceIds.add(traceId)) {
                continue;
            }

            // 策略归因（内存逐条判；差评直接入池不占随机额度）
            List<String> reasons = new ArrayList<>();
            if (badTraceIds.contains(traceId)) {
                reasons.add("NEGATIVE_FEEDBACK");
            }
            if (degraded && !"L0".equals(trace.getDegradeLevel())) {
                reasons.add("DEGRADED");
            }
            if (slow && trace.getLatencyMs() != null && trace.getLatencyMs() > slowThresholdMs) {
                reasons.add("SLOW");
            }
            if (multiTurn && trace.getTurnCount() != null && trace.getTurnCount() >= multiTurnMin) {
                reasons.add("MULTI_TURN");
            }

            boolean collect = false;
            String reason = "";
            if (!reasons.isEmpty()) {
                reason = String.join("+", reasons);
                collect = true;
            } else if (randomEnabled && random.nextInt(100) < randomN) {
                reason = "RANDOM";
                collect = true;
            } else {
                collect = false;
            }

            if (collect && insertCandidate(trace, reason)) {
                collected++;
            } else {
                skipped++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("trigger", trigger);
        result.put("fetched", fetched);
        result.put("negativeFeedback", badTraceIds.size());
        result.put("collected", collected);
        result.put("skipped", skipped);
        return result;
    }

    /** 窗口内差评的 trace_id 集合 */
    private Set<String> loadBadTraceIds() {
        List<FeedbackDO> badList = feedbackMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<FeedbackDO>()
                        .eq(FeedbackDO::getRating, 1)
                        .ge(FeedbackDO::getCreateTime, LocalDateTime.now().minusDays(negativeWindowDays)));
        Set<String> ids = new HashSet<>();
        for (FeedbackDO feedback : badList) {
            if (StringUtils.hasText(feedback.getTraceId())) {
                ids.add(feedback.getTraceId());
            }
        }
        return ids;
    }

    private boolean insertCandidate(TraceLogDO trace, String reason) {
        Long exists = candidateMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EvalCandidateDO>()
                        .eq(EvalCandidateDO::getTraceId, trace.getTraceId()));
        if (exists != null && exists > 0) {
            return false;
        }
        EvalCandidateDO candidate = new EvalCandidateDO();
        candidate.setId(IdUtil.getSnowflake(1, 1).nextId());
        candidate.setTraceId(trace.getTraceId());
        candidate.setQuestion(trace.getQuestion() == null ? "" : trace.getQuestion());
        candidate.setAnswer(trace.getAnswer() == null ? "" : trace.getAnswer());
        candidate.setSessionId(trace.getSessionId() == null ? "" : trace.getSessionId());
        candidate.setGrade(trace.getGrade() == null ? "" : trace.getGrade());
        candidate.setIntent(trace.getIntent() == null ? "" : trace.getIntent());
        candidate.setDegradeLevel(trace.getDegradeLevel() == null ? "L0" : trace.getDegradeLevel());
        candidate.setLatencyMs(trace.getLatencyMs() == null ? 0 : trace.getLatencyMs());
        candidate.setTurnCount(trace.getTurnCount() == null ? 1 : trace.getTurnCount());
        candidate.setSampleReason(reason);
        candidate.setStatus("PENDING");
        candidate.setCollectedAt(LocalDateTime.now());
        candidate.setCreateBy("collector");
        candidate.setUpdateBy("collector");
        candidateMapper.insert(candidate);
        return true;
    }


    /**
     * 候选转正为评测用例（人工采纳；只写业务库主数据，Langfuse 投影由同步器完成）
     */
    public EvalCaseDO adopt(Long candidateId) {
        EvalCandidateDO candidate = candidateMapper.selectById(candidateId);
        if (candidate == null) {
            throw new BusinessException("候选不存在");
        }
        if ("ADOPTED".equals(candidate.getStatus())) {
            throw new BusinessException("候选已采纳");
        }
        EvalCaseDO evalCase = new EvalCaseDO();
        evalCase.setId(IdUtil.getSnowflake(1, 1).nextId());
        evalCase.setCaseNo("C" + new SimpleDateFormat("yyyyMMddHHmmss").format(new java.util.Date())
                + "-" + (candidateId % 1000));
        evalCase.setQuestion(candidate.getQuestion());
        evalCase.setExpectedIntent(candidate.getIntent());
        evalCase.setExpectedSourceIds("");
        evalCase.setExpectedKeywords("");
        evalCase.setStoreCode("S001");
        evalCase.setCategory("online");
        evalCase.setEnabled(1);
        evalCase.setRemark("线上采集: " + candidate.getSampleReason()
                + " / trace=" + candidate.getTraceId());
        evalCase.setCreateBy("collector");
        evalCase.setUpdateBy("collector");
        evalCaseMapper.insert(evalCase);

        candidate.setStatus("ADOPTED");
        candidate.setEvalCaseId(evalCase.getId());
        candidateMapper.updateById(candidate);
        return evalCase;
    }

    /**
     * 拒绝候选（人工审核不通过）
     */
    public void reject(Long candidateId) {
        EvalCandidateDO candidate = candidateMapper.selectById(candidateId);
        if (candidate == null) {
            throw new BusinessException("候选不存在");
        }
        candidate.setStatus("REJECTED");
        candidate.setUpdateBy("manual");
        candidateMapper.updateById(candidate);
    }
}
