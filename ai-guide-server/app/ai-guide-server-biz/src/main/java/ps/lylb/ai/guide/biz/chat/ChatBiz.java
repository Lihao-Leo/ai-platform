package ps.lylb.ai.guide.biz.chat;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.service.trace.TraceLogService;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;
import ps.lylb.ai.guide.biz.degrade.DegradeManager;
import ps.lylb.ai.guide.biz.grade.RequestGrader;
import ps.lylb.ai.guide.biz.governor.OutputGovernor;
import ps.lylb.ai.guide.biz.idempotent.IdempotentService;
import ps.lylb.ai.guide.biz.ratelimit.RateLimitService;
import ps.lylb.ai.guide.biz.sensitive.SensitiveWordFilter;
import ps.lylb.ai.guide.biz.trace.DeadlineContext;
import ps.lylb.ai.guide.biz.trace.StageTracer;
import ps.lylb.ai.guide.biz.trace.TraceContext;
import ps.lylb.ai.guide.model.constants.ErrorCodes;
import ps.lylb.ai.guide.model.constants.StageConstants;
import ps.lylb.ai.guide.model.enums.DegradeLevelEnum;
import ps.lylb.ai.guide.model.enums.GradeEnum;
import ps.lylb.ai.guide.model.enums.ReplyTypeEnum;
import ps.lylb.ai.guide.model.enums.SourceTypeEnum;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.model.request.ChatRequest;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;
import ps.lylb.ai.guide.model.response.ChatResponse;
import ps.lylb.ai.guide.model.response.FactItemVO;
import ps.lylb.ai.guide.model.response.StageCostVO;
import ps.lylb.ai.guide.model.session.SessionContext;
import ps.lylb.ai.guide.service.audit.FactAuditService;
import ps.lylb.ai.guide.service.faq.FaqService;
import ps.lylb.ai.guide.service.intent.IntentService;
import ps.lylb.ai.guide.service.intent.QueryRewriteService;
import ps.lylb.ai.guide.service.intent.SlotExtractor;
import ps.lylb.ai.guide.service.retrieve.BusinessReranker;
import ps.lylb.ai.guide.service.retrieve.RetrievalService;
import ps.lylb.ai.guide.service.session.SessionService;
import ps.lylb.ai.guide.service.verify.FactsVerifyService;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 导购问答主链路编排（L1→L2→L3→L3.5→L4→治理→审计）
 * R1 流量漏斗：LLM 只经 GenerateBiz；A 类直答零 LLM；
 * deadline 级联：端到端预算 1700ms，补检索剩余<400ms 即停。
 */
@Slf4j
@Service
public class ChatBiz {

    @Resource
    private RateLimitService rateLimitService;

    @Resource
    private IdempotentService idempotentService;

    @Resource
    private SensitiveWordFilter sensitiveWordFilter;

    @Resource
    private FaqService faqService;

    @Resource
    private SessionService sessionService;

    @Resource
    private QueryRewriteService queryRewriteService;

    @Resource
    private IntentService intentService;

    @Resource
    private SlotExtractor slotExtractor;

    @Resource
    private RequestGrader requestGrader;

    @Resource
    private RetrievalService retrievalService;

    @Resource
    private FactsVerifyService factsVerifyService;

    @Resource
    private BusinessReranker businessReranker;

    @Resource
    private GenerateBiz generateBiz;

    @Resource
    private FactAuditService factAuditService;

    @Resource
    private RuleCacheManager ruleCacheManager;

    @Resource
    private TraceLogService traceLogService;

    /** Langfuse 观测上报（通路 B：HTTP 直推；langfuse.enabled=false 或未配 Key 时静默跳过） */
    @Resource
    private ObjectProvider<ps.lylb.ai.guide.integration.langfuse.LangfuseTraceReporter> langfuseReporterProvider;

    @Value("${guide.deadline.total-ms:1700}")
    private long totalBudgetMs;

    @Value("${guide.deadline.l1-ms:20}")
    private long l1BudgetMs;

    @Value("${guide.deadline.l2-ms:60}")
    private long l2BudgetMs;

    @Value("${guide.deadline.l3-ms:280}")
    private long l3BudgetMs;

    @Value("${guide.deadline.l35-ms:300}")
    private long l35BudgetMs;

    @Value("${guide.verify.top-n:5}")
    private int topN;

    @Value("${guide.verify.max-supplement-rounds:2}")
    private int maxSupplementRounds;

    @Value("${guide.verify.min-deadline-remaining-ms:400}")
    private long minSupplementRemainingMs;

    /**
     * 主链路入口
     */
    public ChatResponse chat(ChatRequest request) {
        long beginTime = System.currentTimeMillis();
        DeadlineContext deadline = DeadlineContext.start(totalBudgetMs);
        StageTracer tracer = new StageTracer(deadline);
        ChatContext ctx = new ChatContext();
        ctx.setRequest(request);
        ctx.setDeadline(deadline);
        ctx.setTracer(tracer);
        String traceId = TraceContext.getTraceId();
        try {
            ChatResponse response = doChat(request, ctx, tracer);
            response.setTraceId(traceId);
            response.setStages(tracer.snapshot());
            // 幂等结果缓存
            idempotentService.cacheResult(request.getMessageId(), response);
            log.info("问答完成: messageId={}, grade={}, intent={}, degrade={}, totalCost={}ms",
                    request.getMessageId(), response.getGrade(), response.getIntentCode(),
                    response.getDegradeLevel(), System.currentTimeMillis() - beginTime);
            // 线上采集数据源落库（本地 trace 表；Langfuse UI 观测由 LangfuseReporter 承担）
            int turns = ctx.getSession() == null || ctx.getSession().getTurnCount() == null
                    ? 1 : ctx.getSession().getTurnCount();
            traceLogService.recordAsync(request, response, System.currentTimeMillis() - beginTime, turns);
            // 通路 B：Langfuse 富 trace 观测上报（独立失败，不影响主链路与 MQ 管道）
            ps.lylb.ai.guide.integration.langfuse.LangfuseTraceReporter reporter =
                    langfuseReporterProvider.getIfAvailable();
            if (reporter != null) {
                // stage 耗时 → Langfuse span 数据（对齐 Dify 节点粒度：L1/L2/L3/L3.5/L4/GOVERN 各一条 span）
                List<ps.lylb.ai.guide.model.dto.TraceSpanDTO> spans = new ArrayList<>();
                if (tracer.snapshot() != null) {
                    tracer.snapshot().forEach(s -> {
                        // 业务数据优先（T1 契约），预算字段并入同一 metadata
                        Map<String, Object> bizData = new java.util.LinkedHashMap<>();
                        bizData.put("budgetMs", s.getBudgetMs());
                        bizData.put("overBudget", s.isOverBudget());
                        if (s.getBusinessData() != null) {
                            bizData.putAll(s.getBusinessData());
                        }
                        spans.add(ps.lylb.ai.guide.model.dto.TraceSpanDTO.builder()
                                .stage(s.getStage()).costMs(s.getCostMs())
                                .beginTime(s.getBeginTime())
                                .businessData(bizData).build());
                    });
                }
                reporter.reportTrace(request.getMessageId(), request.getContent(),
                        response.getReply(), response.getGrade(), response.getIntentCode(),
                        response.getDegradeLevel(), System.currentTimeMillis() - beginTime,
                        request.getSessionId(), request.getStoreCode(), request.getUserId(),
                        request.getSource(), spans);
            }
            return response;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("问答链路异常: messageId={}", request.getMessageId(), e);
            // 全链路异常兜底：L5 转人工话术
            ChatResponse fallback = baseResponse(request, ctx);
            fallback.setGrade(ctx.getGrade() == null ? GradeEnum.B.getCode() : ctx.getGrade().getGrade());
            fallback.setReply("抱歉，服务开小差了，已为您转接专属导购~");
            fallback.setReplyType(ReplyTypeEnum.HANDOFF_CARD.getCode());
            fallback.setDegradeLevel(DegradeLevelEnum.L5_MANUAL.getCode());
            fallback.setStages(tracer.snapshot());
            return fallback;
        }
    }

    private ChatResponse doChat(ChatRequest request, ChatContext ctx, StageTracer tracer) {
        DeadlineContext deadline = ctx.getDeadline();
        // ===================== L1 接入网关 =====================
        long l1Begin = System.currentTimeMillis();
        if (!rateLimitService.tryAcquire(request.getUserId())) {
            throw new BusinessException(ErrorCodes.TOO_MANY_REQUESTS, "请求过于频繁，请稍后再试");
        }
        List<String> sensitiveHits = sensitiveWordFilter.filter(request.getContent());
        ps.lylb.ai.guide.model.response.FaqVO faqHit =
                faqService.match(request.getContent(), request.getStoreCode());
        java.util.Map<String, Object> l1Biz = new java.util.LinkedHashMap<>();
        l1Biz.put("sensitiveHit", !sensitiveHits.isEmpty());
        l1Biz.put("faqHit", faqHit != null);
        l1Biz.put("faqId", faqHit == null ? null : faqHit.getId());
        tracer.record(StageConstants.L1_ACCESS, l1BudgetMs, System.currentTimeMillis() - l1Begin, l1Biz);

        // 敏感词命中：拒答直出（不走 LLM 不走检索）
        if (!sensitiveHits.isEmpty()) {
            log.warn("敏感词命中拒答: messageId={}", request.getMessageId());
            ChatResponse response = baseResponse(request, ctx);
            response.setGrade(GradeEnum.A.getCode());
            response.setReply(ruleCacheManager.getTemplate(
                    ps.lylb.ai.guide.model.enums.TemplateSceneEnum.SENSITIVE_REFUSE.getCode()));
            response.setReplyType(ReplyTypeEnum.TEXT.getCode());
            response.setDegradeLevel(DegradeLevelEnum.L0_NORMAL.getCode());
            saveSession(ctx, null);
            return response;
        }

        // ===================== L2 理解层 =====================
        long l2Begin = System.currentTimeMillis();
        SessionContext session = sessionService.load(request.getSessionId(),
                request.getUserId(), request.getStoreCode(), request.getChannel());
        ctx.setSession(session);
        String rewritten = queryRewriteService.rewrite(request.getContent(), session);
        ctx.setRewrittenQuery(rewritten);
        SlotResult slots = slotExtractor.extract(rewritten, request.getMentionedSkuIds());
        ctx.setSlots(slots);
        IntentResult intent = intentService.classify(rewritten, ruleCacheManager.getIntentConfigs());
        ctx.setIntent(intent);
        ps.lylb.ai.guide.model.grade.GradeResult grade = requestGrader.grade(rewritten, intent, slots);
        ctx.setGrade(grade);
        java.util.Map<String, Object> l2Biz = new java.util.LinkedHashMap<>();
        l2Biz.put("rewriteRaw", request.getContent());
        l2Biz.put("rewriteFinal", rewritten);
        l2Biz.put("slotsJson", ctx.slotsJson());
        l2Biz.put("intent", intent.getIntentCode());
        l2Biz.put("intentScore", intent.getScore());
        l2Biz.put("grade", grade.getGrade());
        tracer.record(StageConstants.L2_UNDERSTAND, l2BudgetMs, System.currentTimeMillis() - l2Begin, l2Biz);

        // ===================== A 类：FAQ 直答（零 LLM）=====================
        if (faqHit != null) {
            ctx.setHitFaq(true);
            ctx.setFaqId(faqHit.getId());
            ChatResponse response = baseResponse(request, ctx);
            response.setGrade(GradeEnum.A.getCode());
            response.setIntentCode(faqHit.getIntentCode());
            response.setReply(faqHit.getAnswer() + "\n" + disclaimer());
            response.setReplyType(ReplyTypeEnum.TEXT.getCode());
            response.setDegradeLevel(DegradeLevelEnum.L0_NORMAL.getCode());
            response.setHitFaq(true);
            response.setFaqId(faqHit.getId());
            saveSession(ctx, null);
            return response;
        }
        // A 级但 FAQ 未命中：按 B 类检索继续（FAQ 直答是 A 的唯一形态）
        if (GradeEnum.A.getCode().equals(grade.getGrade())) {
            grade.setGrade(GradeEnum.B.getCode());
            grade.setReason(grade.getReason() + "->FAQ_MISS_FALLBACK_B");
        }

        // ===================== L3 检索层 =====================
        List<Candidate> candidates = retrieveCandidates(ctx, null, tracer);
        if (candidates.isEmpty()) {
            return emptyCandidatesResponse(ctx, tracer);
        }

        // ===================== B 类：候选 → 生成（无核验）=====================
        if (!GradeEnum.C.getCode().equals(grade.getGrade())) {
            // B 类未核验动态事实（R4）：候选静态 snippet 作参考语境注入，价格/库存全局禁提
            FactsPackage contextFacts = new FactsPackage();
            contextFacts.setDisclaimer(disclaimer());
            contextFacts.setForbiddenTopics(new ArrayList<>(Arrays.asList("价格", "库存")));
            contextFacts.setAnswerGround(renderCandidateContext(candidates));
            contextFacts.setAliveCount(candidates.size());
            GenerateBiz.GenerationResult generated = generateBiz.generateWithGovernance(
                    rewritten, contextFacts, candidates, request.getUserId(), deadline);
            ctx.setReply(generated.getReply());
            ChatResponse response = baseResponse(request, ctx);
            response.setGrade(grade.getGrade());
            response.setIntentCode(intent.getIntentCode());
            response.setIntentName(intent.getIntentName());
            response.setReply(generated.getReply());
            response.setReplyType(generated.getReplyType().getCode());
            response.setDegradeLevel(generated.getDegradeLevel().getCode());
            response.setForbiddenTopics(contextFacts.getForbiddenTopics());
            response.setDisclaimer(disclaimer());
            saveSession(ctx, topCandidateIds(candidates, topN));
            return response;
        }

        // ===================== C 类：L3.5 核验全链路 =====================
        // 必核验三类 ID：候选池 + 点名 SKU + 上一轮复述（合并去重，点名/复述不在候选中时结构化补入）
        List<Candidate> mustVerify = mergeMustVerify(candidates, slots, session);
        ctx.setCandidates(mustVerify);
        java.util.Map<String, Object> l35Biz = new java.util.LinkedHashMap<>();
        l35Biz.put("verifyIds", mustVerify.stream().map(Candidate::getSourceId)
                .collect(java.util.stream.Collectors.toList()));
        FactsPackage factsPackage = tracer.trace(StageConstants.L35_VERIFY, l35BudgetMs, l35Biz,
                () -> factsVerifyService.verifyAndPackage(mustVerify, request.getStoreCode(), disclaimer()));
        ctx.setFactsPackage(factsPackage);
        fillVerifyBiz(l35Biz, factsPackage);

        // 存活=0：核验熔断转交接，禁止生成（不许自由发挥"暂时没找到哦"）
        if (factsPackage.getAliveCount() == 0) {
            DegradeManager degrade = new DegradeManager();
            degrade.escalate(DegradeLevelEnum.L3_VERIFY_BREAKER);
            ChatResponse response = baseResponse(request, ctx);
            response.setGrade(GradeEnum.C.getCode());
            response.setIntentCode(intent.getIntentCode());
            response.setIntentName(intent.getIntentName());
            response.setReply(generateBiz.renderHandoff());
            response.setReplyType(ReplyTypeEnum.HANDOFF_CARD.getCode());
            response.setDegradeLevel(degrade.getCurrent().getCode());
            response.setExcludedIds(excludedIds(factsPackage));
            response.setForbiddenTopics(factsPackage.getForbiddenTopics());
            response.setDisclaimer(disclaimer());
            response.setFacts(toFactVOs(factsPackage));
            auditC(request, ctx, factsPackage);
            saveSession(ctx, null);
            return response;
        }

        // 补检索：存活不足 TopN 且轮次<2 且 deadline 剩余≥400ms
        int supplementRounds = 0;
        while (factsPackage.getAliveCount() < topN
                && supplementRounds < maxSupplementRounds
                && deadline.remainingMs() >= minSupplementRemainingMs) {
            supplementRounds++;
            List<String> knownIds = allKnownIds(mustVerify, factsPackage);
            List<Candidate> nextBatch = retrieveCandidates(ctx, knownIds, tracer);
            if (nextBatch.isEmpty()) {
                break;
            }
            List<Candidate> supplement = mergeMustVerify(nextBatch, slots, session);
            java.util.Map<String, Object> supplementBiz = new java.util.LinkedHashMap<>();
            supplementBiz.put("round", supplementRounds);
            supplementBiz.put("verifyIds", supplement.stream().map(Candidate::getSourceId)
                    .collect(java.util.stream.Collectors.toList()));
            FactsPackage supplementFacts = tracer.trace(StageConstants.L35_VERIFY, l35BudgetMs, supplementBiz,
                    () -> factsVerifyService.verifyAndPackage(supplement, request.getStoreCode(), disclaimer()));
            fillVerifyBiz(supplementBiz, supplementFacts);
            mergeFacts(factsPackage, supplementFacts);
            log.info("补检索第{}轮: 新增存活={}", supplementRounds, factsPackage.getAliveCount());
        }

        // 业务重排（基于已核验事实，取存活 TopN）
        List<Candidate> aliveCandidates = aliveCandidates(mustVerify, factsPackage);
        long rerankBegin = System.currentTimeMillis();
        java.util.List<String> orderBefore = aliveCandidates.stream().map(Candidate::getSourceId)
                .collect(java.util.stream.Collectors.toList());
        businessReranker.rerank(aliveCandidates, factsPackage.getItems(), request.getStoreCode());
        java.util.Map<String, Object> rerankBiz = new java.util.LinkedHashMap<>();
        rerankBiz.put("orderBefore", orderBefore);
        rerankBiz.put("orderAfter", aliveCandidates.stream().map(Candidate::getSourceId)
                .collect(java.util.stream.Collectors.toList()));
        tracer.record("L3-RERANK", 50, System.currentTimeMillis() - rerankBegin, rerankBiz);
        if (aliveCandidates.size() > topN) {
            aliveCandidates = aliveCandidates.subList(0, topN);
        }
        orderFactsByRerank(factsPackage, aliveCandidates);

        // ===================== L4 生成 + 输出治理 =====================
        java.util.Map<String, Object> l4Biz = new java.util.LinkedHashMap<>();
        GenerateBiz.GenerationResult generated = tracer.trace(StageConstants.L4_GENERATE,
                deadlineOf(deadline, l4Budget()), l4Biz, () -> generateBiz.generateWithGovernance(
                        rewritten, factsPackage, mustVerify, request.getUserId(), deadline));
        l4Biz.put("replyType", generated.getReplyType().getCode());
        l4Biz.put("degradeLevel", generated.getDegradeLevel().getCode());
        l4Biz.put("factsCount", factsPackage.getItems() == null ? 0 : factsPackage.getItems().size());
        l4Biz.put("answerGroundLen",
                factsPackage.getAnswerGround() == null ? 0 : factsPackage.getAnswerGround().length());
        if (generated.isGovernorRetryUsed()) {
            ctx.setGovernorRetryUsed(ctx.getGovernorRetryUsed() + 1);
            tracer.record(StageConstants.GOVERN, 0, 0);
        }
        // 生成段降级（L1/L2）同步到链路上下文，供审计与响应取最终级别
        ctx.escalate(generated.getDegradeLevel());

        ChatResponse response = baseResponse(request, ctx);
        response.setGrade(GradeEnum.C.getCode());
        response.setIntentCode(intent.getIntentCode());
        response.setIntentName(intent.getIntentName());
        response.setReply(generated.getReply());
        response.setReplyType(generated.getReplyType().getCode());
        response.setDegradeLevel(DegradeLevelEnum.max(generated.getDegradeLevel(), ctx.getDegradeLevel()).getCode());
        response.setExcludedIds(excludedIds(factsPackage));
        response.setForbiddenTopics(factsPackage.getForbiddenTopics());
        response.setDisclaimer(disclaimer());
        response.setFacts(toFactVOs(factsPackage));

        // ===================== 事实审计（R4 覆盖率 100%）=====================
        auditC(request, ctx, factsPackage);
        saveSession(ctx, aliveIds(factsPackage));
        return response;
    }

    private long l4Budget() {
        return 900;
    }

    /**
     * B 类候选语境渲染：候选 snippet（静态文案，R2/R3 合规）拼为生成参考
     */
    private String renderCandidateContext(List<Candidate> candidates) {
        StringBuilder sb = new StringBuilder();
        for (Candidate candidate : candidates) {
            if (StringUtils.hasText(candidate.getSnippet())) {
                sb.append("- ").append(candidate.getSnippet()).append("\n");
            }
        }
        return sb.toString();
    }

    private long deadlineOf(DeadlineContext deadline, long budget) {
        if (deadline == null) {
            return budget;
        }
        long remaining = deadline.remainingMs();
        return remaining > 0 && remaining < budget ? remaining : budget;
    }

    /**
     * 核验阶段业务数据回填：误杀率/剔除正确率评测的数据源（excluded 带理由，截断50）
     */
    private void fillVerifyBiz(java.util.Map<String, Object> l35Biz, FactsPackage factsPackage) {
        l35Biz.put("aliveCount", factsPackage.getAliveCount());
        java.util.List<Map<String, Object>> excluded = new ArrayList<>();
        if (factsPackage.getExcluded() != null) {
            int cap = 0;
            for (ps.lylb.ai.guide.model.facts.ExcludedItem item : factsPackage.getExcluded()) {
                if (cap++ >= 50) {
                    break;
                }
                Map<String, Object> row = new java.util.LinkedHashMap<>();
                row.put("sourceId", item.getSourceId());
                row.put("reason", item.getReason());
                excluded.add(row);
            }
        }
        l35Biz.put("excluded", excluded);
        l35Biz.put("aliveIds", factsPackage.getItems() == null ? java.util.Collections.emptyList()
                : factsPackage.getItems().stream().map(ps.lylb.ai.guide.model.facts.FactItem::getSourceId)
                        .collect(java.util.stream.Collectors.toList()));
    }

    private List<Candidate> retrieveCandidates(ChatContext ctx, List<String> excludeIds, StageTracer tracer) {
        RetrievalQuery query = new RetrievalQuery();
        query.setRewrittenQuery(ctx.getRewrittenQuery());
        query.setStoreCode(ctx.getRequest().getStoreCode());
        query.setSlots(ctx.getSlots());
        query.setMentionedIds(ctx.getSlots() == null ? null : ctx.getSlots().getSkuIds());
        query.setExcludeIds(excludeIds);
        java.util.Map<String, Object> l3Biz = new java.util.LinkedHashMap<>();
        l3Biz.put("query", ctx.getRewrittenQuery());
        List<Candidate> candidates = tracer.trace(StageConstants.L3_RETRIEVE, l3BudgetMs, l3Biz,
                () -> retrievalService.retrieve(query));
        // 候选列表（sourceId/score/rank，截断50）——recall@K/MRR 归因数据源
        java.util.List<Map<String, Object>> ranked = new ArrayList<>();
        for (int i = 0; i < candidates.size() && i < 50; i++) {
            Candidate c = candidates.get(i);
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("sourceId", c.getSourceId());
            row.put("sourceType", c.getSourceType());
            row.put("score", c.getScore());
            row.put("rank", i + 1);
            ranked.add(row);
        }
        l3Biz.put("candidates", ranked);
        l3Biz.put("candidateCount", candidates.size());
        l3Biz.put("channelDegraded", retrievalService.isDegradedLastRetrieve());
        return candidates;
    }

    /**
     * 合并必核验三类 ID（R4）：检索候选 + 点名 SKU + 上一轮复述
     */
    private List<Candidate> mergeMustVerify(List<Candidate> candidates, SlotResult slots, SessionContext session) {
        Map<String, Candidate> merged = new java.util.LinkedHashMap<>();
        for (Candidate candidate : candidates) {
            merged.put(candidate.getSourceId(), candidate);
        }
        if (slots != null && slots.getSkuIds() != null) {
            for (String skuId : slots.getSkuIds()) {
                merged.computeIfAbsent(skuId, id -> Candidate.builder()
                        .sourceId(id).sourceType(SourceTypeEnum.SKU.getCode()).score(0.0).snippet("").build());
            }
        }
        if (session != null && session.getLastReferIds() != null) {
            for (String referId : session.getLastReferIds()) {
                merged.computeIfAbsent(referId, id -> Candidate.builder()
                        .sourceId(id).sourceType(SourceTypeEnum.SKU.getCode()).score(0.0).snippet("").build());
            }
        }
        return new ArrayList<>(merged.values());
    }

    private void mergeFacts(FactsPackage target, FactsPackage supplement) {
        if (target == supplement) {
            return;
        }
        Set<String> known = new HashSet<>();
        for (ps.lylb.ai.guide.model.facts.FactItem item : target.getItems()) {
            known.add(item.getSourceId());
        }
        for (ps.lylb.ai.guide.model.facts.FactItem item : supplement.getItems()) {
            if (known.add(item.getSourceId())) {
                target.addItem(item);
            }
        }
        for (ps.lylb.ai.guide.model.facts.ExcludedItem item : supplement.getExcluded()) {
            if (known.add(item.getSourceId())) {
                target.addExcluded(item);
            }
        }
        for (String topic : supplement.getForbiddenTopics()) {
            if (!target.getForbiddenTopics().contains(topic)) {
                target.getForbiddenTopics().add(topic);
            }
        }
        target.setAliveCount(target.getItems().size());
        target.setAnswerGround(null);
        // 重渲 answerGround
        target.setAnswerGround(renderGround(target));
    }

    private String renderGround(FactsPackage factsPackage) {
        // 补检索合并后重渲事实清单（渲染逻辑与 FactsVerifyServiceImpl 保持一致的字段协议）
        StringBuilder sb = new StringBuilder();
        for (ps.lylb.ai.guide.model.facts.FactItem item : factsPackage.getItems()) {
            if (item.getFields() == null || item.getFields().isEmpty()) {
                continue;
            }
            sb.append("- ").append(item.getSourceType()).append("[").append(item.getSourceId()).append("] ")
                    .append(item.getFields().getOrDefault("title", ""));
            if (item.getFields().containsKey("price")) {
                sb.append("：价格").append(item.getFields().get("price")).append("元");
            }
            if (item.getFields().containsKey("stock_quantity")) {
                sb.append("，".concat("0".equals(item.getFields().get("stock_quantity")) ? "本店无货需调货" : "本店有货"));
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private ChatResponse emptyCandidatesResponse(ChatContext ctx, StageTracer tracer) {
        ChatResponse response = baseResponse(ctx.getRequest(), ctx);
        response.setGrade(ctx.getGrade().getGrade());
        response.setIntentCode(ctx.getIntent().getIntentCode());
        response.setIntentName(ctx.getIntent().getIntentName());
        if (GradeEnum.C.getCode().equals(ctx.getGrade().getGrade())) {
            // C 类无候选 → 转交接
            response.setReply(generateBiz.renderHandoff());
            response.setReplyType(ReplyTypeEnum.HANDOFF_CARD.getCode());
            response.setDegradeLevel(DegradeLevelEnum.L3_VERIFY_BREAKER.getCode());
        } else {
            // B 类无候选 → FAQ 兜底话术
            response.setReply(templateOr(ps.lylb.ai.guide.model.enums.TemplateSceneEnum.L4_RETRIEVE,
                    "这个问题我暂时答不好，您可以试试问我们店的热门活动哦~"));
            response.setReplyType(ReplyTypeEnum.TEXT.getCode());
            response.setDegradeLevel(DegradeLevelEnum.L4_RETRIEVE_FALLBACK.getCode());
        }
        response.setDisclaimer(disclaimer());
        saveSession(ctx, null);
        return response;
    }

    private String templateOr(ps.lylb.ai.guide.model.enums.TemplateSceneEnum scene, String defaultText) {
        String template = ruleCacheManager.getTemplate(scene.getCode());
        return StringUtils.hasText(template) ? template : defaultText;
    }

    private String disclaimer() {
        return templateOr(ps.lylb.ai.guide.model.enums.TemplateSceneEnum.DISCLAIMER, "（价格与库存以门店实时为准）");
    }

    private List<String> allKnownIds(List<Candidate> mustVerify, FactsPackage factsPackage) {
        Set<String> ids = new LinkedHashSet<>();
        for (Candidate candidate : mustVerify) {
            ids.add(candidate.getSourceId());
        }
        for (ps.lylb.ai.guide.model.facts.FactItem item : factsPackage.getItems()) {
            ids.add(item.getSourceId());
        }
        for (ps.lylb.ai.guide.model.facts.ExcludedItem item : factsPackage.getExcluded()) {
            ids.add(item.getSourceId());
        }
        return new ArrayList<>(ids);
    }

    private List<Candidate> aliveCandidates(List<Candidate> mustVerify, FactsPackage factsPackage) {
        List<Candidate> alive = new ArrayList<>();
        for (Candidate candidate : mustVerify) {
            for (ps.lylb.ai.guide.model.facts.FactItem item : factsPackage.getItems()) {
                if (item.getSourceId().equals(candidate.getSourceId())
                        && item.getFields() != null && !item.getFields().isEmpty()) {
                    alive.add(candidate);
                    break;
                }
            }
        }
        return alive;
    }

    /**
     * 按业务重排顺序重排 facts（answerGround/审计与展示顺序一致）
     */
    private void orderFactsByRerank(FactsPackage factsPackage, List<Candidate> aliveCandidates) {
        Map<String, Integer> order = new java.util.HashMap<>();
        for (int i = 0; i < aliveCandidates.size(); i++) {
            order.put(aliveCandidates.get(i).getSourceId(), i);
        }
        factsPackage.getItems().sort((a, b) -> {
            Integer oa = order.get(a.getSourceId());
            Integer ob = order.get(b.getSourceId());
            int va = oa == null ? Integer.MAX_VALUE : oa;
            int vb = ob == null ? Integer.MAX_VALUE : ob;
            return Integer.compare(va, vb);
        });
        factsPackage.setAnswerGround(renderGround(factsPackage));
    }

    private void auditC(ChatRequest request, ChatContext ctx, FactsPackage factsPackage) {
        try {
            FactAuditService.AuditContext auditContext = new FactAuditService.AuditContext()
                    .messageId(request.getMessageId())
                    .sessionId(request.getSessionId())
                    .userId(request.getUserId())
                    .storeCode(request.getStoreCode())
                    .traceId(TraceContext.getTraceId())
                    .grade(GradeEnum.C.getCode())
                    .verifyBatchId(factsPackage.getVerifyBatchId())
                    .degradeLevel(ctx.getDegradeLevel().getCode())
                    .verifyCostMs(0);
            factAuditService.recordBatch(auditContext, factsPackage.getItems(), factsPackage.getExcluded());
        } catch (Exception e) {
            log.error("事实审计失败: messageId={}, {}", request.getMessageId(), e.getMessage());
        }
    }

    private void saveSession(ChatContext ctx, List<String> referIds) {
        try {
            SessionContext session = ctx.getSession();
            if (session == null) {
                return;
            }
            session.setTurnCount(session.getTurnCount() == null ? 1 : session.getTurnCount() + 1);
            // 最近 3 轮用户问题（LLM 改写上下文）
            if (session.getRecentQueries() == null) {
                session.setRecentQueries(new java.util.ArrayList<>());
            }
            session.getRecentQueries().add(ctx.getRequest().getContent());
            while (session.getRecentQueries().size() > 3) {
                session.getRecentQueries().remove(0);
            }
            session.setLastIntentCode(ctx.getIntent() == null ? null : ctx.getIntent().getIntentCode());
            session.setLastSlotsJson(ctx.slotsJson());
            if (referIds != null) {
                session.setLastReferIds(referIds);
            }
            session.setLastMessageId(ctx.getRequest().getMessageId());
            session.setLastReplyType(ctx.getReplyType() == null ? null : ctx.getReplyType().getCode());
            sessionService.save(session);
        } catch (Exception e) {
            log.warn("会话保存失败: {}", e.getMessage());
        }
    }

    private List<String> topCandidateIds(List<Candidate> candidates, int n) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < candidates.size() && i < n; i++) {
            if ("SKU".equals(candidates.get(i).getSourceType())) {
                ids.add(candidates.get(i).getSourceId());
            }
        }
        return ids;
    }

    private List<String> aliveIds(FactsPackage factsPackage) {
        List<String> ids = new ArrayList<>();
        for (ps.lylb.ai.guide.model.facts.FactItem item : factsPackage.getItems()) {
            if (item.getFields() != null && !item.getFields().isEmpty()
                    && "SKU".equals(item.getSourceType())) {
                ids.add(item.getSourceId());
            }
        }
        return ids;
    }

    private List<String> excludedIds(FactsPackage factsPackage) {
        List<String> ids = new ArrayList<>();
        for (ps.lylb.ai.guide.model.facts.ExcludedItem item : factsPackage.getExcluded()) {
            ids.add(item.getSourceId());
        }
        return ids;
    }

    private List<FactItemVO> toFactVOs(FactsPackage factsPackage) {
        List<FactItemVO> vos = new ArrayList<>();
        for (ps.lylb.ai.guide.model.facts.FactItem item : factsPackage.getItems()) {
            FactItemVO vo = new FactItemVO();
            vo.setSourceId(item.getSourceId());
            vo.setSourceType(item.getSourceType());
            vo.setStatus(item.getStatus());
            vo.setSnapshotAt(item.getSnapshotAt());
            vo.setFields(item.getFields());
            vo.setExcluded(false);
            vos.add(vo);
        }
        for (ps.lylb.ai.guide.model.facts.ExcludedItem item : factsPackage.getExcluded()) {
            FactItemVO vo = new FactItemVO();
            vo.setSourceId(item.getSourceId());
            vo.setSourceType(item.getSourceType());
            vo.setStatus("UNKNOWN");
            vo.setExcluded(true);
            vo.setExcludeReason(item.getReason());
            vos.add(vo);
        }
        return vos;
    }

    private ChatResponse baseResponse(ChatRequest request, ChatContext ctx) {
        ChatResponse response = new ChatResponse();
        response.setMessageId(request.getMessageId());
        response.setSessionId(request.getSessionId());
        return response;
    }
}
