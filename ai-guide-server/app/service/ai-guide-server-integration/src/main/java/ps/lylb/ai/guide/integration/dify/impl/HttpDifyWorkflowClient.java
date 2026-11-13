package ps.lylb.ai.guide.integration.dify.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.integration.config.ChaosProperties;
import ps.lylb.ai.guide.integration.config.DifyWorkflowProperties;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowClient;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowRequest;
import ps.lylb.ai.guide.integration.dify.DifyWorkflowResponse;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Dify 工作流 HTTP 实现（guide.mock.dify=false 时启用）
 * 重试骨架参照 DifyKnowledgeClient（429/5xx 指数退避），序列化统一 Jackson
 * 生成层预算 900ms：最多重试 1 次，最终失败抛 BusinessException 由上层降级
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.dify", havingValue = "false", matchIfMissing = true)
public class HttpDifyWorkflowClient implements DifyWorkflowClient {

    @Resource
    private DifyWorkflowProperties properties;

    @Resource
    private ChaosProperties chaosProperties;

    @Resource(name = "difyRestTemplate")
    private RestTemplate difyRestTemplate;

    @Override
    public DifyWorkflowResponse runWorkflow(DifyWorkflowRequest request) {
        if (chaosProperties.isDifyFail()) {
            throw new BusinessException("Dify故障注入(chaos)");
        }
        String url = properties.getBaseUrl() + "/v1/workflows/run";
        int maxAttempts = properties.getRetryMaxAttempts();
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("Authorization", "Bearer " + properties.getApiKey());
                ResponseEntity<String> response = difyRestTemplate.exchange(url, HttpMethod.POST,
                        new HttpEntity<>(JsonUtil.toJson(request.buildBody()), headers), String.class);
                if (response.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS
                        || response.getStatusCode().is5xxServerError()) {
                    log.warn("Dify工作流限流/服务端异常，第{}次重试", attempt);
                    if (attempt < maxAttempts) {
                        sleepBackoff(attempt);
                        continue;
                    }
                    throw new BusinessException("Dify工作流失败: " + response.getStatusCodeValue());
                }
                Map<String, Object> root = JsonUtil.fromJson(response.getBody(),
                        new TypeReference<Map<String, Object>>() {
                        });
                return parseResponse(root);
            } catch (BusinessException e) {
                throw e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException("Dify工作流调用被中断");
            } catch (Exception e) {
                if (attempt >= maxAttempts) {
                    log.error("Dify工作流调用失败: {}", e.getMessage());
                    throw new BusinessException("Dify工作流调用失败: " + e.getMessage());
                }
                try {
                    sleepBackoff(attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new BusinessException("Dify工作流调用被中断");
                }
            }
        }
        throw new BusinessException("Dify工作流超过最大重试次数");
    }

    @Override
    public DifyWorkflowRequest buildRequest(FactsPackage factsPackage, String userQuestion,
                                            String userId, String answerStyleHint) {
        DifyWorkflowRequest request = new DifyWorkflowRequest();
        request.setUser(userId == null ? properties.getUser() : userId);
        // facts 包注入规范：answer_ground 唯一事实来源（锁定段）；forbidden_topics 绝对禁提；
        // excluded 不得出现；disclaimer 必附。锁定段在提示词模板中，运营不可删改
        Map<String, Object> inputs = new HashMap<>();
        inputs.put("answer_ground", factsPackage.getAnswerGround() == null ? "" : factsPackage.getAnswerGround());
        inputs.put("forbidden_topics", String.join(",", factsPackage.getForbiddenTopics()));
        inputs.put("excluded_items", joinExcluded(factsPackage));
        inputs.put("disclaimer", factsPackage.getDisclaimer() == null ? "" : factsPackage.getDisclaimer());
        inputs.put("user_question", userQuestion);
        if (answerStyleHint != null) {
            inputs.put("answer_style", answerStyleHint);
        }
        request.setInputs(inputs);
        return request;
    }

    private String joinExcluded(FactsPackage factsPackage) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < factsPackage.getExcluded().size(); i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append(factsPackage.getExcluded().get(i).getSourceId());
        }
        return sb.toString();
    }

    private DifyWorkflowResponse parseResponse(Map<String, Object> root) {
        DifyWorkflowResponse result = new DifyWorkflowResponse();
        if (root == null) {
            throw new BusinessException("Dify工作流响应解析失败");
        }
        result.setWorkflowRunId((String) root.get("workflow_run_id"));
        result.setStatus((String) root.getOrDefault("status", "succeeded"));
        Object dataObj = root.get("data");
        if (dataObj instanceof Map) {
            Map<String, Object> data = (Map<String, Object>) dataObj;
            result.setStatus((String) data.getOrDefault("status", result.getStatus()));
            Object outputs = data.get("outputs");
            if (outputs instanceof Map) {
                Object answer = ((Map<String, Object>) outputs).get("answer");
                result.setAnswer(answer == null ? "" : String.valueOf(answer));
            }
            Object usage = data.get("total_tokens");
            if (usage instanceof Number) {
                result.setTotalTokens(((Number) usage).intValue());
            }
        }
        if (!"succeeded".equals(result.getStatus())) {
            throw new BusinessException("Dify工作流执行失败: " + result.getStatus());
        }
        return result;
    }

    private void sleepBackoff(int attempt) throws InterruptedException {
        long backoff = properties.getRetryInterval() * (1L << (attempt - 1));
        long jitter = ThreadLocalRandom.current().nextLong(properties.getRetryInterval());
        Thread.sleep(backoff + jitter);
    }
}
