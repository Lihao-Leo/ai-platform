package ps.lylb.ai.guide.biz.chat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;
import ps.lylb.ai.guide.biz.grade.RequestGrader;
import ps.lylb.ai.guide.biz.idempotent.IdempotentService;
import ps.lylb.ai.guide.biz.ratelimit.RateLimitService;
import ps.lylb.ai.guide.biz.sensitive.SensitiveWordFilter;
import ps.lylb.ai.guide.biz.trace.TraceContext;
import ps.lylb.ai.guide.model.enums.DegradeLevelEnum;
import ps.lylb.ai.guide.model.enums.ExcludeReasonEnum;
import ps.lylb.ai.guide.model.enums.ReplyTypeEnum;
import ps.lylb.ai.guide.model.facts.ExcludedItem;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.grade.GradeResult;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.model.request.ChatRequest;
import ps.lylb.ai.guide.model.response.ChatResponse;
import ps.lylb.ai.guide.model.response.FaqVO;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 主链路编排单测（mock 全部下游，验证 ChatBiz 编排正确性）：
 * A 类 FAQ 直答零 LLM；C 类全链路审计落库；存活=0 转交接禁止生成。
 */
class ChatBizTest {

    private ChatBiz chatBiz;

    private RateLimitService rateLimitService;
    private IdempotentService idempotentService;
    private SensitiveWordFilter sensitiveWordFilter;
    private FaqService faqService;
    private SessionService sessionService;
    private QueryRewriteService queryRewriteService;
    private IntentService intentService;
    private SlotExtractor slotExtractor;
    private RequestGrader requestGrader;
    private RetrievalService retrievalService;
    private FactsVerifyService factsVerifyService;
    private BusinessReranker businessReranker;
    private GenerateBiz generateBiz;
    private FactAuditService factAuditService;
    private RuleCacheManager ruleCacheManager;
    private ps.lylb.ai.guide.service.trace.TraceLogService traceLogService;

    @BeforeEach
    void setUp() {
        rateLimitService = mock(RateLimitService.class);
        idempotentService = mock(IdempotentService.class);
        sensitiveWordFilter = mock(SensitiveWordFilter.class);
        faqService = mock(FaqService.class);
        sessionService = mock(SessionService.class);
        queryRewriteService = mock(QueryRewriteService.class);
        intentService = mock(IntentService.class);
        slotExtractor = mock(SlotExtractor.class);
        requestGrader = mock(RequestGrader.class);
        retrievalService = mock(RetrievalService.class);
        factsVerifyService = mock(FactsVerifyService.class);
        businessReranker = mock(BusinessReranker.class);
        generateBiz = mock(GenerateBiz.class);
        factAuditService = mock(FactAuditService.class);
        ruleCacheManager = mock(RuleCacheManager.class);
        traceLogService = mock(ps.lylb.ai.guide.service.trace.TraceLogService.class);

        chatBiz = new ChatBiz();
        inject("rateLimitService", rateLimitService);
        inject("idempotentService", idempotentService);
        inject("sensitiveWordFilter", sensitiveWordFilter);
        inject("faqService", faqService);
        inject("sessionService", sessionService);
        inject("queryRewriteService", queryRewriteService);
        inject("intentService", intentService);
        inject("slotExtractor", slotExtractor);
        inject("requestGrader", requestGrader);
        inject("retrievalService", retrievalService);
        inject("factsVerifyService", factsVerifyService);
        inject("businessReranker", businessReranker);
        inject("generateBiz", generateBiz);
        inject("factAuditService", factAuditService);
        inject("ruleCacheManager", ruleCacheManager);
        inject("traceLogService", traceLogService);
        // Langfuse 上报通路：getIfAvailable 返回 null → 跳过上报分支
        inject("langfuseReporterProvider",
                (org.springframework.beans.factory.ObjectProvider<ps.lylb.ai.guide.integration.langfuse.LangfuseTraceReporter>)
                        org.mockito.Mockito.mock(org.springframework.beans.factory.ObjectProvider.class));
        inject("totalBudgetMs", 1700L);
        inject("l1BudgetMs", 20L);
        inject("l2BudgetMs", 60L);
        inject("l3BudgetMs", 280L);
        inject("l35BudgetMs", 300L);
        inject("topN", 5);
        inject("maxSupplementRounds", 2);
        inject("minSupplementRemainingMs", 400L);

        // 公共桩
        when(rateLimitService.tryAcquire(anyString())).thenReturn(true);
        when(sensitiveWordFilter.filter(anyString())).thenReturn(Collections.emptyList());
        when(faqService.match(anyString(), anyString())).thenReturn(null);
        when(sessionService.load(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(new SessionContext());
        when(queryRewriteService.rewrite(anyString(), any(SessionContext.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(intentService.classify(anyString(), anyList())).thenReturn(intent("PRICE_CONSULT"));
        when(ruleCacheManager.getTemplate(anyString())).thenReturn("（价格与库存以门店实时为准）");
        TraceContext.init("trace-test", "caller-test");
    }

    private void inject(String field, Object value) {
        org.springframework.test.util.ReflectionTestUtils.setField(chatBiz, field, value);
    }

    private ChatRequest request(String messageId, String content, List<String> mentioned) {
        ChatRequest request = new ChatRequest();
        request.setMessageId(messageId);
        request.setSessionId("s1");
        request.setUserId("u1");
        request.setStoreCode("S001");
        request.setContent(content);
        request.setMentionedSkuIds(mentioned);
        return request;
    }

    private IntentResult intent(String code) {
        IntentResult intent = new IntentResult();
        intent.setIntentCode(code);
        intent.setIntentName(code);
        return intent;
    }

    @Test
    void faqHitAnswersDirectlyWithoutLlm() {
        FaqVO faq = new FaqVO();
        faq.setId(4001L);
        faq.setAnswer("您好呀~");
        faq.setIntentCode("GREETING");
        when(faqService.match(anyString(), anyString())).thenReturn(faq);
        when(requestGrader.grade(anyString(), any(IntentResult.class), any(SlotResult.class)))
                .thenReturn(grade("A"));
        when(intentService.classify(anyString(), anyList())).thenReturn(intent("GREETING"));

        ChatResponse response = chatBiz.chat(request("m1", "你好", null));

        assertEquals("A", response.getGrade());
        assertEquals(Boolean.TRUE, response.getHitFaq());
        assertTrue(response.getReply().contains("您好呀"));
        assertTrue(response.getReply().contains("以门店实时为准"));
        // R1：A 类零 LLM
        verify(generateBiz, never()).generateWithGovernance(anyString(), any(FactsPackage.class),
                anyList(), anyString(), any());
    }

    @Test
    void classCTriggerFullPipelineWithAudit() {
        // 分级：点名 SKU → C
        when(requestGrader.grade(anyString(), any(IntentResult.class), any(SlotResult.class)))
                .thenReturn(grade("C"));
        when(slotExtractor.extract(anyString(), anyList()))
                .thenReturn(SlotResult.builder().skuIds(new ArrayList<>(Collections.singletonList("P001"))).build());
        when(retrievalService.retrieve(any(RetrievalQuery.class)))
                .thenReturn(new ArrayList<>(Arrays.asList(
                        Candidate.builder().sourceId("P001").sourceType("SKU").score(2.0).snippet("").build(),
                        Candidate.builder().sourceId("P002").sourceType("SKU").score(1.0).snippet("").build())));

        // facts：P001 存活（价格+库存），P002 剔除（下架）
        FactsPackage factsPackage = new FactsPackage();
        factsPackage.setVerifyBatchId("vb-test");
        factsPackage.setDisclaimer("（价格与库存以门店实时为准）");
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("title", "焕活保湿面霜");
        fields.put("price", "259.00");
        fields.put("stock_quantity", "15");
        factsPackage.addItem(FactItem.builder().sourceId("P001").sourceType("SKU")
                .fields(fields).status("OK").snapshotAt(System.currentTimeMillis()).build());
        factsPackage.addExcluded(new ExcludedItem("P002", "SKU",
                ExcludeReasonEnum.OFF_SHELF.getCode(), "已下架"));
        factsPackage.setAliveCount(1);
        factsPackage.setAnswerGround("- 商品[P001] 焕活保湿面霜：价格259.00元，本店有货\n");
        when(factsVerifyService.verifyAndPackage(anyList(), eq("S001"), anyString()))
                .thenReturn(factsPackage);

        when(generateBiz.generateWithGovernance(anyString(), any(FactsPackage.class),
                anyList(), anyString(), any()))
                .thenReturn(new GenerateBiz.GenerationResult(
                        "焕活保湿面霜现在价格259.00元哦", ReplyTypeEnum.TEXT,
                        DegradeLevelEnum.L0_NORMAL, false, true));
        when(businessReranker.rerank(anyList(), anyList(), anyString()))
                .thenAnswer(inv -> inv.getArgument(0));

        ChatResponse response = chatBiz.chat(request("m2", "P001现在多少钱，有活动吗",
                Collections.singletonList("P001")));

        assertEquals("C", response.getGrade());
        // facts：1 存活（带快照）+ 1 剔除明细
        assertEquals(2, response.getFacts().size());
        assertEquals("P001", response.getFacts().get(0).getSourceId());
        assertEquals("P002", response.getFacts().get(1).getSourceId());
        assertEquals(Boolean.TRUE, response.getFacts().get(1).getExcluded());
        assertEquals("P002", response.getExcludedIds().get(0));
        // R4：审计 100% 落库
        verify(factAuditService).recordBatch(any(FactAuditService.AuditContext.class),
                anyList(), anyList());
        // L4 已调用
        verify(generateBiz).generateWithGovernance(anyString(), any(FactsPackage.class),
                anyList(), anyString(), any());
    }

    @Test
    void zeroAliveHandoffWithoutGeneration() {
        when(requestGrader.grade(anyString(), any(IntentResult.class), any(SlotResult.class)))
                .thenReturn(grade("C"));
        when(slotExtractor.extract(anyString(), anyList()))
                .thenReturn(SlotResult.builder().skuIds(new ArrayList<>(Collections.singletonList("P001"))).build());
        when(retrievalService.retrieve(any(RetrievalQuery.class)))
                .thenReturn(new ArrayList<>(Collections.singletonList(
                        Candidate.builder().sourceId("P001").sourceType("SKU").score(2.0).snippet("").build())));

        FactsPackage factsPackage = new FactsPackage();
        factsPackage.setVerifyBatchId("vb-test");
        factsPackage.setDisclaimer("");
        factsPackage.addExcluded(new ExcludedItem("P001", "SKU",
                ExcludeReasonEnum.OFF_SHELF.getCode(), "已下架"));
        factsPackage.setAliveCount(0);
        factsPackage.setAnswerGround("");
        when(factsVerifyService.verifyAndPackage(anyList(), eq("S001"), anyString()))
                .thenReturn(factsPackage);
        when(generateBiz.renderHandoff()).thenReturn("已为您转接专属导购");

        ChatResponse response = chatBiz.chat(request("m3", "P001还有吗",
                Collections.singletonList("P001")));

        assertEquals(ReplyTypeEnum.HANDOFF_CARD.getCode(), response.getReplyType());
        assertEquals(DegradeLevelEnum.L3_VERIFY_BREAKER.getCode(), response.getDegradeLevel());
        assertTrue(response.getReply().contains("转接专属导购"));
        // 存活=0：禁止生成（R4 红线）
        verify(generateBiz, never()).generateWithGovernance(anyString(), any(FactsPackage.class),
                anyList(), anyString(), any());
    }

    private GradeResult grade(String g) {
        GradeResult result = new GradeResult();
        result.setGrade(g);
        result.setReason("TEST");
        return result;
    }
}
