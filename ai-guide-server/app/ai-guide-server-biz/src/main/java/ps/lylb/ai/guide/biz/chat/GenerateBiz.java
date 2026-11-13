package ps.lylb.ai.guide.biz.chat;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;
import ps.lylb.ai.guide.biz.degrade.DegradeManager;
import ps.lylb.ai.guide.biz.governor.OutputGovernor;
import ps.lylb.ai.guide.biz.trace.DeadlineContext;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowClient;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowRequest;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowResponse;
import ps.lylb.ai.guide.model.enums.DegradeLevelEnum;
import ps.lylb.ai.guide.model.enums.ReplyTypeEnum;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.service.generate.TemplateAnswerRenderer;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.util.List;

/**
 * L4 生成编排（R1：LLM 只在此处调用，每请求至多 1 次 + 治理重试 1 次）
 * 链路：Dify 工作流（facts 注入）→ 超时/异常 → L1 模板话术降级
 * → 输出治理 → 失败重试1次 → 仍失败 → L2 事实卡片降级
 */
@Slf4j
@Service
public class GenerateBiz {

    @Resource
    private DifyWorkflowClient difyWorkflowClient;

    @Resource
    private TemplateAnswerRenderer templateAnswerRenderer;

    @Resource
    private OutputGovernor outputGovernor;

    @Resource
    private RuleCacheManager ruleCacheManager;

    @Value("${guide.deadline.l4-ms:900}")
    private long l4BudgetMs;

    @Data
    @AllArgsConstructor
    public static class GenerationResult {
        /** 最终回复话术 */
        private String reply;
        /** 回复类型 */
        private ReplyTypeEnum replyType;
        /** 生成后降级级别（L0/L1/L2） */
        private DegradeLevelEnum degradeLevel;
        /** 治理重试是否使用（R1 例外埋点） */
        private boolean governorRetryUsed;
        /** 本次实际是否调用了 LLM */
        private boolean llmCalled;
    }

    /**
     * 生成 + 治理（C 类全链路尾段；B 类 facts 为空走轻治理）
     *
     * @param userQuestion 用户问题
     * @param factsPackage facts 包（B 类传空包）
     * @param candidates   全量候选（治理禁提检测用）
     * @param userId       终端用户
     * @param deadline     端到端 deadline
     */
    public GenerationResult generateWithGovernance(String userQuestion, FactsPackage factsPackage,
                                                   List<Candidate> candidates, String userId,
                                                   DeadlineContext deadline) {
        DegradeManager degrade = new DegradeManager();
        // 生成前置判定：L3 及以上禁止生成（转交接由 ChatBiz 处理）
        if (!degrade.isGenerationAllowed()) {
            return new GenerationResult(renderHandoff(), ReplyTypeEnum.HANDOFF_CARD,
                    degrade.getCurrent(), false, false);
        }
        // L4 生成（剩余预算收敛）
        String reply;
        boolean llmCalled = false;
        try {
            if (deadline != null && deadline.remainingMs() < l4BudgetMs / 4) {
                // 剩余预算不足 L4 预算 1/4：直接模板降级，不再等 LLM
                log.warn("L4剩余预算不足，直接模板降级: remaining={}ms", deadline.remainingMs());
                throw new BusinessException("L4预算不足");
            }
            DifyWorkflowRequest request = difyWorkflowClient.buildRequest(factsPackage, userQuestion, userId, null);
            DifyWorkflowResponse response = difyWorkflowClient.runWorkflow(request);
            reply = response.getAnswer();
            llmCalled = true;
        } catch (Exception e) {
            log.warn("Dify生成失败，L1模板降级: {}", e.getMessage());
            degrade.escalate(DegradeLevelEnum.L1_GENERATE_FALLBACK);
            reply = templateAnswerRenderer.renderFromTemplate(
                    ruleCacheManager.getTemplate(ps.lylb.ai.guide.model.enums.TemplateSceneEnum.L1_GENERATE.getCode()),
                    factsPackage);
        }
        // 输出治理（B 类 facts 空包：治理仅检测空回复）
        OutputGovernor.GovernResult govern = outputGovernor.check(reply, factsPackage, candidates);
        if (!govern.isPassed()) {
            // 治理重试 1 次（R1 唯一例外）
            if (outputGovernor.isRetryEnabled() && llmCalled) {
                log.warn("输出治理未通过，重试1次: violations={}", govern.getViolations());
                try {
                    DifyWorkflowRequest request = difyWorkflowClient.buildRequest(
                            factsPackage, userQuestion, userId,
                            MockDifyRetryHint.STRICT_FACT_ONLY);
                    DifyWorkflowResponse retry = difyWorkflowClient.runWorkflow(request);
                    OutputGovernor.GovernResult retryGovern = outputGovernor.check(retry.getAnswer(), factsPackage, candidates);
                    if (retryGovern.isPassed()) {
                        return new GenerationResult(retry.getAnswer(), ReplyTypeEnum.TEXT,
                                degrade.getCurrent(), true, true);
                    }
                } catch (Exception e) {
                    log.warn("治理重试生成失败: {}", e.getMessage());
                }
            }
            // 重试仍失败/未启用：L2 事实卡片降级
            degrade.escalate(DegradeLevelEnum.L2_VERIFY_DEGRADE);
            String factCard = templateAnswerRenderer.renderFactCard(
                    ruleCacheManager.getTemplate(ps.lylb.ai.guide.model.enums.TemplateSceneEnum.FACT_CARD.getCode()),
                    factsPackage);
            return new GenerationResult(factCard, ReplyTypeEnum.FACT_CARD, degrade.getCurrent(), true, llmCalled);
        }
        return new GenerationResult(reply, ReplyTypeEnum.TEXT, degrade.getCurrent(), false, llmCalled);
    }

    /**
     * 交接话术（存活=0 / L3 熔断）
     */
    public String renderHandoff() {
        String template = ruleCacheManager.getTemplate(
                ps.lylb.ai.guide.model.enums.TemplateSceneEnum.HANDOFF.getCode());
        return template == null ? "暂时没有找到合适的商品，已为您转接专属导购，会尽快回复您~" : template;
    }

    /** 治理重试提示词标记（真实链路映射 Dify 提示词入参） */
    public static final class MockDifyRetryHint {
        private MockDifyRetryHint() {
        }

        public static final String STRICT_FACT_ONLY = "STRICT_FACT_ONLY";
    }
}
