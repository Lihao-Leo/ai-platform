package ps.lylb.ai.knowledge.integration.embedding;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.knowledge.integration.config.EmbeddingProperties;
import ps.lylb.ai.knowledge.util.BusinessException;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * Ollama embedding 客户端（OpenAI 兼容 /v1/embeddings）
 * bge-m3 1024 维；向量 L2 归一化（IP 度量下等价余弦，与 guide-server 查询侧同口径）
 */
@Slf4j
@Component
public class EmbeddingClient {

    @Resource
    private EmbeddingProperties embeddingProperties;

    @Resource(name = "ollamaRestTemplate")
    private RestTemplate ollamaRestTemplate;

    /**
     * 批量编码 + L2 归一化（自动分批；Ollama 批量超限 400 时减半重试）
     */
    public List<double[]> embedBatch(List<String> texts) {
        List<double[]> all = new ArrayList<>(texts.size());
        int batch = Math.max(embeddingProperties.getBatchSize(), 1);
        for (int start = 0; start < texts.size(); start += batch) {
            List<String> sub = texts.subList(start, Math.min(start + batch, texts.size()));
            all.addAll(embedOnce(sub, sub.size()));
        }
        return all;
    }

    private List<double[]> embedOnce(List<String> texts, int batchSize) {
        String url = embeddingProperties.getUrl() + "/v1/embeddings";
        JSONObject body = new JSONObject();
        body.put("model", embeddingProperties.getModel());
        body.put("input", texts);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            String resp = ollamaRestTemplate.postForObject(url, new HttpEntity<>(body.toJSONString(), headers), String.class);
            JSONObject root = JSON.parseObject(resp);
            JSONArray data = root.getJSONArray("data");
            if (data == null || data.isEmpty()) {
                throw new BusinessException("embedding 响应缺少 data");
            }
            List<double[]> vectors = new ArrayList<>(data.size());
            // 按 index 排序对齐输入顺序
            data.sort((a, b) -> Integer.compare(
                    ((JSONObject) a).getIntValue("index"), ((JSONObject) b).getIntValue("index")));
            for (int i = 0; i < data.size(); i++) {
                JSONArray emb = data.getJSONObject(i).getJSONArray("embedding");
                double[] vector = new double[emb.size()];
                double norm = 0;
                for (int j = 0; j < emb.size(); j++) {
                    vector[j] = emb.getDoubleValue(j);
                    norm += vector[j] * vector[j];
                }
                norm = Math.sqrt(norm);
                if (norm > 0) {
                    for (int j = 0; j < vector.length; j++) {
                        vector[j] /= norm;
                    }
                }
                vectors.add(vector);
            }
            return vectors;
        } catch (BusinessException e) {
            throw e;
        } catch (org.springframework.web.client.HttpClientErrorException.TooManyRequests
                 | org.springframework.web.client.HttpClientErrorException.BadRequest e) {
            // Ollama 批量条数上限：减半重试
            if (batchSize > 1) {
                log.warn("embedding 批量超限，减半重试: batch={} -> {}", batchSize, batchSize / 2);
                List<double[]> result = new ArrayList<>(texts.size());
                int half = Math.max(batchSize / 2, 1);
                for (int start = 0; start < texts.size(); start += half) {
                    result.addAll(embedOnce(texts.subList(start, Math.min(start + half, texts.size())), half));
                }
                return result;
            }
            log.error("embedding 调用失败: {}", e.getMessage());
            throw new BusinessException("embedding 调用失败: " + e.getMessage());
        } catch (Exception e) {
            log.error("embedding 调用失败: {}", e.getMessage());
            throw new BusinessException("embedding 调用失败: " + e.getMessage());
        }
    }
}
