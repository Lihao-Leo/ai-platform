package ps.lylb.ai.guide.integration.nlp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;

/**
 * NLP 意图小分类客户端（ai-guide-nlp Python 服务）
 * L2"规则+小模型"的小模型部分：embedding 相似度分类，非 LLM（R1 合规）
 */
@Slf4j
@Component
public class NlpIntentClient {

    @Resource
    private ps.lylb.ai.guide.integration.config.NlpProperties nlpProperties;

    @Resource(name = "embeddingRestTemplate")
    private RestTemplate embeddingRestTemplate;

    /**
     * 意图分类
     *
     * @throws BusinessException 服务不可用/超时（调用方降级为规则兜底）
     */
    public NlpIntentResponse classify(String text, NlpIntentRequest request) {
        request.setText(text);
        String url = nlpProperties.getNlpUrl() + "/v1/intent/classify";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            String resp = embeddingRestTemplate.postForObject(url,
                    new HttpEntity<>(JsonUtil.toJson(request), headers), String.class);
            NlpIntentResponse result = JsonUtil.fromJson(resp, NlpIntentResponse.class);
            if (result == null) {
                throw new BusinessException("NLP意图响应解析失败");
            }
            return result;
        } catch (Exception e) {
            log.warn("NLP意图分类调用失败（降级规则兜底）: {}", e.getMessage());
            throw new BusinessException("NLP意图分类调用失败: " + e.getMessage());
        }
    }
}
