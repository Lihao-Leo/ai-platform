package ps.lylb.ai.guide.integration.embedding.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.integration.config.EmbeddingProperties;
import ps.lylb.ai.guide.integration.embedding.EmbeddingClient;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Embedding HTTP 实现（OpenAI /v1/embeddings 兼容协议）
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.embedding", havingValue = "false", matchIfMissing = true)
public class HttpEmbeddingClient implements EmbeddingClient {

    @Resource
    private EmbeddingProperties embeddingProperties;

    @Resource(name = "embeddingRestTemplate")
    private RestTemplate embeddingRestTemplate;

    @Override
    public List<Float> embed(String text) {
        String url = embeddingProperties.getBaseUrl() + "/v1/embeddings";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (StringUtils.hasText(embeddingProperties.getApiKey())) {
            headers.set("Authorization", "Bearer " + embeddingProperties.getApiKey());
        }
        Map<String, Object> body = new HashMap<>();
        body.put("model", embeddingProperties.getModel());
        body.put("input", text);
        try {
            String resp = embeddingRestTemplate.postForObject(url, new HttpEntity<>(JsonUtil.toJson(body), headers), String.class);
            Map<String, Object> root = JsonUtil.fromJson(resp, new TypeReference<Map<String, Object>>() {
            });
            List<Map<String, Object>> data = (List<Map<String, Object>>) root.get("data");
            List<Number> raw = (List<Number>) data.get(0).get("embedding");
            List<Float> vector = new java.util.ArrayList<>(raw.size());
            for (Number n : raw) {
                vector.add(n.floatValue());
            }
            return vector;
        } catch (Exception e) {
            log.error("Embedding调用失败: {}", e.getMessage());
            throw new ps.lylb.ai.guide.util.BusinessException("Embedding调用失败");
        }
    }
}
