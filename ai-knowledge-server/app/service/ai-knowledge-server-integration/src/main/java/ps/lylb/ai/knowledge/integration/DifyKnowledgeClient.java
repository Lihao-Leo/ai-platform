package ps.lylb.ai.knowledge.integration;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.knowledge.integration.config.DifyApiConfig;
import ps.lylb.ai.knowledge.integration.dify.DifyCreateDocumentRequest;
import ps.lylb.ai.knowledge.integration.dify.DifyDatasetResponse;
import ps.lylb.ai.knowledge.integration.dify.DifyDocumentMeta;
import ps.lylb.ai.knowledge.integration.dify.DifyDocumentResponse;
import ps.lylb.ai.knowledge.integration.dify.DifySegmentBatchRequest;
import ps.lylb.ai.knowledge.integration.dify.DifySegmentResponse;
import ps.lylb.ai.knowledge.integration.dify.DifySegmentUpdateRequest;
import ps.lylb.ai.knowledge.model.enums.IndexingTechnique;
import ps.lylb.ai.knowledge.util.BusinessException;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Dify 知识库 API 客户端
 */
@Slf4j
@Component
public class DifyKnowledgeClient {

    @Resource
    private DifyApiConfig difyApiConfig;

    @Resource(name = "difyRestTemplate")
    private RestTemplate difyRestTemplate;

    /**
     * 创建 Dataset
     * retrievalMethod: semantic_search / full_text_search / keyword_search / hybrid_search
     */
    public DifyDatasetResponse createDataset(String name, String retrievalMethod) {
        JSONObject body = new JSONObject();
        body.put("name", name);
        body.put("permission", "all_team_members");
        body.put("indexing_technique", IndexingTechnique.HIGH_QUALITY);
        // Dify API 要求 retrieval_model 为嵌套对象，内含 search_method 字段
        JSONObject retrievalModel = new JSONObject();
        retrievalModel.put("search_method", retrievalMethod);
        retrievalModel.put("reranking_enable", false);
        retrievalModel.put("top_k", 3);
        retrievalModel.put("score_threshold_enabled", false);
        body.put("retrieval_model", retrievalModel);
        body.put("embedding_model", difyApiConfig.getEmbeddingModel());
        body.put("embedding_model_provider", difyApiConfig.getEmbeddingModelProvider());
        return executeWithRetry(HttpMethod.POST, "/v1/datasets", body.toJSONString(), DifyDatasetResponse.class);
    }

    /**
     * 获取 Dataset 信息（用于验证 dataset 是否存在）
     */
    public DifyDatasetResponse getDataset(String datasetId) {
        String url = "/v1/datasets/" + datasetId;
        return executeWithRetry(HttpMethod.GET, url, null, DifyDatasetResponse.class);
    }

    /**
     * 通过文本创建文档
     */
    public DifyDocumentResponse createDocumentByText(String datasetId, DifyCreateDocumentRequest request) {
        String url = "/v1/datasets/" + datasetId + "/document/create_by_text";
        return executeWithRetry(HttpMethod.POST, url, JSON.toJSONString(request), DifyDocumentResponse.class);
    }

    /**
     * 删除文档
     */
    public void deleteDocument(String datasetId, String documentId) {
        String url = "/v1/datasets/" + datasetId + "/documents/" + documentId;
        executeWithRetry(HttpMethod.DELETE, url, null, Void.class);
    }

    /**
     * 清空知识库下所有文档：先分页列出全部文档ID，再逐个删除。
     * 先取全量再删，避免"边删边翻页"导致的分页错位。返回成功删除数量。
     */
    public int clearDocuments(String datasetId) {
        List<String> docIds = new ArrayList<>();
        int page = 1;
        while (true) {
            JSONObject resp = executeWithRetry(HttpMethod.GET,
                    "/v1/datasets/" + datasetId + "/documents?page=" + page + "&limit=100",
                    null, JSONObject.class);
            JSONArray arr = resp.getJSONArray("data");
            if (arr == null || arr.isEmpty()) {
                break;
            }
            for (int i = 0; i < arr.size(); i++) {
                String docId = arr.getJSONObject(i).getString("id");
                if (docId != null) {
                    docIds.add(docId);
                }
            }
            if (arr.size() < 100) {
                break;
            }
            page++;
            if (page > 1000) {
                log.warn("清理Dify文档翻页超过1000页，停止: datasetId={}", datasetId);
                break;
            }
        }

        int deleted = 0;
        for (String docId : docIds) {
            try {
                deleteDocument(datasetId, docId);
                deleted++;
            } catch (Exception e) {
                log.warn("清理Dify文档失败 datasetId={} docId={}: {}", datasetId, docId, e.getMessage());
            }
        }
        return deleted;
    }

    /**
     * 分页列出文档元数据（id/name/updated_at），供运营手改保护与清空场景复用
     */
    public List<DifyDocumentMeta> listDocumentsWithMeta(String datasetId) {
        List<DifyDocumentMeta> result = new ArrayList<>();
        int page = 1;
        while (true) {
            com.alibaba.fastjson.JSONObject resp = executeWithRetry(HttpMethod.GET,
                    "/v1/datasets/" + datasetId + "/documents?page=" + page + "&limit=100",
                    null, com.alibaba.fastjson.JSONObject.class);
            com.alibaba.fastjson.JSONArray arr = resp.getJSONArray("data");
            if (arr == null || arr.isEmpty()) {
                break;
            }
            for (int i = 0; i < arr.size(); i++) {
                DifyDocumentMeta meta = JSON.parseObject(arr.getJSONObject(i).toJSONString(), DifyDocumentMeta.class);
                if (meta != null && meta.getId() != null) {
                    result.add(meta);
                }
            }
            if (arr.size() < 100) {
                break;
            }
            page++;
            if (page > 1000) {
                log.warn("列出Dify文档翻页超过1000页，停止: datasetId={}", datasetId);
                break;
            }
        }
        return result;
    }

    /**
     * 列出文档下全部 segment（chunk 级增量 diff 基础）；分页拉全量
     */
    public List<DifySegmentResponse> listSegments(String datasetId, String documentId) {
        List<DifySegmentResponse> result = new ArrayList<>();
        int page = 1;
        while (true) {
            com.alibaba.fastjson.JSONObject resp = executeWithRetry(HttpMethod.GET,
                    "/v1/datasets/" + datasetId + "/documents/" + documentId + "/segments?page=" + page + "&limit=100",
                    null, com.alibaba.fastjson.JSONObject.class);
            com.alibaba.fastjson.JSONArray arr = resp.getJSONArray("data");
            if (arr == null || arr.isEmpty()) {
                break;
            }
            for (int i = 0; i < arr.size(); i++) {
                DifySegmentResponse segment = JSON.parseObject(arr.getJSONObject(i).toJSONString(), DifySegmentResponse.class);
                if (segment != null && segment.getId() != null) {
                    result.add(segment);
                }
            }
            if (arr.size() < 100) {
                break;
            }
            page++;
            if (page > 500) {
                log.warn("列出Dify segments翻页超过500页，停止: documentId={}", documentId);
                break;
            }
        }
        return result;
    }

    /**
     * 批量创建 segments（POST .../segments，body.segments[].content）
     */
    public void createSegments(String datasetId, String documentId, List<String> contents) {
        if (contents == null || contents.isEmpty()) {
            return;
        }
        DifySegmentBatchRequest request = new DifySegmentBatchRequest();
        for (String content : contents) {
            request.getSegments().add(new DifySegmentBatchRequest.SegmentItem(content));
        }
        String url = "/v1/datasets/" + datasetId + "/documents/" + documentId + "/segments";
        executeWithRetry(HttpMethod.POST, url, JSON.toJSONString(request), Void.class);
    }

    /**
     * 更新单个 segment 内容（PUT .../segments/{segment_id}）
     */
    public void updateSegment(String datasetId, String documentId, String segmentId, String content) {
        DifySegmentUpdateRequest request = new DifySegmentUpdateRequest();
        request.setContent(content);
        String url = "/v1/datasets/" + datasetId + "/documents/" + documentId + "/segments/" + segmentId;
        executeWithRetry(HttpMethod.PUT, url, JSON.toJSONString(request), Void.class);
    }

    /**
     * 删除单个 segment
     */
    public void deleteSegment(String datasetId, String documentId, String segmentId) {
        String url = "/v1/datasets/" + datasetId + "/documents/" + documentId + "/segments/" + segmentId;
        executeWithRetry(HttpMethod.DELETE, url, null, Void.class);
    }

    /**
     * 带指数退避重试的 HTTP 请求
     * 429 / 5xx 自动重试，退避间隔 = baseInterval * 2^(attempt-1) + 随机抖动
     */
    private <T> T executeWithRetry(HttpMethod method, String path, String body, Class<T> responseType) {
        String url = difyApiConfig.getBaseUrl() + path;
        int maxAttempts = difyApiConfig.getRetryMaxAttempts();
        long baseInterval = difyApiConfig.getRetryInterval();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.set("Authorization", "Bearer " + difyApiConfig.getApiKey());

                HttpEntity<String> entity = new HttpEntity<>(body, headers);
                ResponseEntity<String> response = difyRestTemplate.exchange(url, method, entity, String.class);

                if (response.getStatusCode().is2xxSuccessful()) {
                    if (responseType == Void.class) {
                        return null;
                    }
                    return JSON.parseObject(response.getBody(), responseType);
                }

                if (response.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS) {
                    log.warn("Dify API 限流，第{}次重试，path={}", attempt, path);
                    if (attempt < maxAttempts) {
                        sleepWithBackoff(baseInterval, attempt);
                        continue;
                    }
                }

                throw new BusinessException("Dify API调用失败，状态码: " + response.getStatusCodeValue());

            } catch (BusinessException e) {
                throw e;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new BusinessException("Dify API调用被中断");
            } catch (Exception e) {
                if (attempt == maxAttempts) {
                    log.error("Dify API调用失败，path={}，attempt={}", path, attempt, e);
                    throw new BusinessException("Dify API调用失败: " + e.getMessage());
                }
                log.warn("Dify API调用异常，第{}次重试，path={}", attempt, path);
                try {
                    sleepWithBackoff(baseInterval, attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new BusinessException("Dify API调用被中断");
                }
            }
        }
        throw new BusinessException("Dify API调用超过最大重试次数");
    }

    /**
     * 指数退避 + 随机抖动: baseInterval * 2^(attempt-1) + [0, baseInterval)
     */
    private void sleepWithBackoff(long baseInterval, int attempt) throws InterruptedException {
        long backoff = baseInterval * (1L << (attempt - 1));
        long jitter = ThreadLocalRandom.current().nextLong(baseInterval);
        Thread.sleep(backoff + jitter);
    }
}
