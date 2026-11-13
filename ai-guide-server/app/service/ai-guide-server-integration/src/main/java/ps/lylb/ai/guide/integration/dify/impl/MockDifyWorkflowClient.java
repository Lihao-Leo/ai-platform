package ps.lylb.ai.guide.integration.dify.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.ChaosProperties;
import ps.lylb.ai.guide.integration.config.DifyWorkflowProperties;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowClient;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowRequest;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowResponse;
import ps.lylb.ai.guide.model.facts.FactsPackage;

import javax.annotation.Resource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Dify 工作流 Mock 实现（本地冒烟）
 * 按 answer_ground 逐条拼装话术 + disclaimer；
 * 可注入受治理的"编造数值"（供 OutputGovernor 数值溯源测试，默认关闭）。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.dify", havingValue = "true")
public class MockDifyWorkflowClient implements DifyWorkflowClient {

    /** 编造数值触发词（仅当 inputs.answer_style 含 __INJECT_BAD_PRICE__ 时生效，供治理单测） */
    public static final String INJECT_BAD_PRICE_FLAG = "__INJECT_BAD_PRICE__";

    private static final Map<String, AtomicLong> RUN_COUNTER = new ConcurrentHashMap<>();

    @Resource
    private DifyWorkflowProperties properties;

    @Resource
    private ChaosProperties chaosProperties;

    @Override
    public DifyWorkflowResponse runWorkflow(DifyWorkflowRequest request) {
        if (chaosProperties.isDifyFail()) {
            throw new ps.lylb.ai.guide.util.BusinessException("Dify故障注入(chaos)");
        }
        Map<String, Object> inputs = request.getInputs();
        String answerGround = String.valueOf(inputs.getOrDefault("answer_ground", ""));
        String disclaimer = String.valueOf(inputs.getOrDefault("disclaimer", ""));

        StringBuilder answer = new StringBuilder();
        String[] lines = answerGround.split("\n");
        boolean first = true;
        for (String line : lines) {
            if (line.trim().isEmpty()) {
                continue;
            }
            answer.append(first ? "" : "\n").append(line.trim());
            first = false;
        }
        if (answer.length() == 0) {
            answer.append("亲，暂时没有找到完全匹配的商品哦~");
        }
        // 治理联测：注入编造价格（走真实链路时 OutputGovernor 应拦截）
        String style = String.valueOf(inputs.getOrDefault("answer_style", ""));
        if (style.contains(INJECT_BAD_PRICE_FLAG)) {
            answer.append("\n现在只要129.9元！");
        }
        if (!disclaimer.isEmpty()) {
            answer.append("\n").append(disclaimer);
        }
        DifyWorkflowResponse response = new DifyWorkflowResponse();
        response.setStatus("succeeded");
        response.setAnswer(answer.toString());
        String user = request.getUser() == null ? "mock" : request.getUser();
        long seq = RUN_COUNTER.computeIfAbsent(user, k -> new AtomicLong()).incrementAndGet();
        response.setWorkflowRunId("mock-run-" + seq);
        response.setTotalTokens(answer.length());
        log.debug("MockDify生成: runId={}, answerLen={}", response.getWorkflowRunId(), answer.length());
        return response;
    }

    @Override
    public DifyWorkflowRequest buildRequest(FactsPackage factsPackage, String userQuestion,
                                            String userId, String answerStyleHint) {
        DifyWorkflowRequest request = new DifyWorkflowRequest();
        request.setUser(userId == null ? properties.getUser() : userId);
        Map<String, Object> inputs = new java.util.HashMap<>();
        inputs.put("answer_ground", factsPackage.getAnswerGround() == null ? "" : factsPackage.getAnswerGround());
        inputs.put("forbidden_topics", String.join(",", factsPackage.getForbiddenTopics()));
        inputs.put("excluded_items", factsPackage.getExcluded().size());
        inputs.put("disclaimer", factsPackage.getDisclaimer() == null ? "" : factsPackage.getDisclaimer());
        inputs.put("user_question", userQuestion);
        if (answerStyleHint != null) {
            inputs.put("answer_style", answerStyleHint);
        }
        request.setInputs(inputs);
        return request;
    }
}
