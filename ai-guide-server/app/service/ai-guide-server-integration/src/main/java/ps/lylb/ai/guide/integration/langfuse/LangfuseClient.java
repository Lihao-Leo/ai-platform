package ps.lylb.ai.guide.integration.langfuse;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Langfuse 客户端（Ingestion 上报 + Traces 查询 + Dataset/Run/Score 评测 API）
 * - 上报：POST /api/public/ingestion（batch，trace-create/span-create 事件）
 * - 采集：GET /api/public/traces（分页）
 * - 评测集投影：dataset / dataset-items（按 metadata.sid upsert，DatasetSync 调用）
 * - 实验对比：dataset-runs / dataset-run-items / scores（EvalRunner 回写，Run 对比数据源）
 * 认证：Basic base64(publicKey:secretKey)
 * 已知版本行为：GET dataset-items 的 datasetId 过滤参数不生效（返回全项目条目），upsert 侧已按 sid 客户端过滤
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "langfuse.enabled", havingValue = "true", matchIfMissing = false)
public class LangfuseClient {

    @Resource
    private LangfuseProperties properties;

    @Resource(name = "langfuseRestTemplate")
    private RestTemplate langfuseRestTemplate;

    private String authHeader() {
        String token = Base64.getEncoder().encodeToString(
                (properties.getPublicKey() + ":" + properties.getSecretKey())
                        .getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Authorization", authHeader());
        return headers;
    }

    /**
     * 批量上报 trace（trace-create 事件）
     *
     * @param events 每个元素: {id, timestamp, name, sessionId, input, output, metadata, latency}
     * @return 成功条数
     */
    public int ingestTraces(List<JSONObject> events) {
        if (events == null || events.isEmpty()) {
            return 0;
        }
        JSONObject body = new JSONObject();
        body.put("batch", new ArrayList<>(events));
        try {
            HttpEntity<String> entity = new HttpEntity<>(JSON.toJSONString(body), headers());
            langfuseRestTemplate.exchange(properties.getUrl() + "/api/public/ingestion",
                    HttpMethod.POST, entity, String.class);
            return events.size();
        } catch (Exception e) {
            throw new BusinessException("Langfuse 上报失败: " + e.getMessage());
        }
    }

    /**
     * 查询线上 traces（采集器数据源）
     *
     * @param fromTimestamp 起始时间（ISO8601，如 2026-10-12T00:00:00Z），可空
     * @param limit         单页条数（≤50）
     * @param page          页码（1 起）
     * @return {data: [{id, timestamp, name, sessionId, input, output, metadata, latency}], meta}
     */
    public JSONObject queryTraces(String fromTimestamp, int limit, int page) {
        StringBuilder url = new StringBuilder(properties.getUrl() + "/api/public/traces?limit=" + limit + "&page=" + page);
        if (StringUtils.hasText(fromTimestamp)) {
            url.append("&fromTimestamp=").append(fromTimestamp);
        }
        try {
            HttpEntity<String> entity = new HttpEntity<>(headers());
            org.springframework.http.ResponseEntity<String> resp = langfuseRestTemplate.exchange(
                    url.toString(), HttpMethod.GET, entity, String.class);
            return JSON.parseObject(resp.getBody());
        } catch (Exception e) {
            throw new BusinessException("Langfuse traces 查询失败: " + e.getMessage());
        }
    }
    // ===================== 评测集投影（Dataset / DatasetItems） =====================

    /** 确保 dataset 存在，返回 datasetId */
    public String ensureDataset(String name, String description) {
        JSONObject body = new JSONObject();
        body.put("name", name);
        if (StringUtils.hasText(description)) {
            body.put("description", description);
        }
        try {
            langfuseRestTemplate.exchange(properties.getUrl() + "/api/public/datasets",
                    HttpMethod.POST, new HttpEntity<>(body.toJSONString(), headers()), String.class);
        } catch (Exception ignore) {
            // 已存在（409/400）属预期；其余错误由下方 GET 兜底校验
        }
        JSONObject ds = getForJson(properties.getUrl() + "/api/public/datasets/"
                + urlEncode(name));
        JSONObject data = ds == null ? null : (ds.containsKey("data") ? ds.getJSONObject("data") : ds);
        return data == null ? null : data.getString("id");
    }

    /** 拉取 dataset 全部 items（按 datasetName 客户端过滤，规避 datasetId 参数失效） */
    public List<JSONObject> listDatasetItems(String datasetName) {
        List<JSONObject> matched = new ArrayList<>();
        int page = 1;
        while (true) {
            JSONObject resp = getForJson(properties.getUrl()
                    + "/api/public/dataset-items?page=" + page + "&limit=100");
            if (resp == null) {
                break;
            }
            JSONArray dataArray = resp.getJSONArray("data");
            if (dataArray == null || dataArray.isEmpty()) {
                break;
            }
            for (int i = 0; i < dataArray.size(); i++) {
                JSONObject item = dataArray.getJSONObject(i);
                if (datasetName.equals(item.getString("datasetName"))) {
                    matched.add(item);
                }
            }
            if (dataArray.size() < 100) {
                break;
            }
            page++;
        }
        return matched;
    }

    /**
     * 按 sid upsert dataset item。
     * 本版本（v4.42）dataset-items 单体端点仅支持 DELETE（PUT/POST/PATCH 均 405），
     * 故已存在（metadata.sid 命中）时采用"删除重建"（投影以业务库为准，与主从契约一致）
     *
     * @return datasetItemId
     */
    public String upsertDatasetItem(String datasetName, String sid, Object input,
                                    String expectedOutput, Object metadata) {
        for (JSONObject item : listDatasetItems(datasetName)) {
            JSONObject itemMeta = item.getJSONObject("metadata");
            if (itemMeta != null && sid.equals(itemMeta.getString("sid"))) {
                try {
                    langfuseRestTemplate.exchange(
                            properties.getUrl() + "/api/public/dataset-items/" + item.getString("id"),
                            HttpMethod.DELETE, new HttpEntity<>(headers()), String.class);
                } catch (Exception e) {
                    throw new BusinessException("Langfuse dataset-item 删除失败(重建前): " + e.getMessage());
                }
                break;   // 命中即删旧，走下方统一创建
            }
        }
        JSONObject body = new JSONObject();
        body.put("datasetName", datasetName);
        body.put("input", input);
        body.put("expectedOutput", expectedOutput == null ? "" : expectedOutput);
        body.put("metadata", metadata);
        JSONObject resp = postForJson(properties.getUrl() + "/api/public/dataset-items", body);
        JSONObject data = resp == null ? null : (resp.containsKey("data") ? resp.getJSONObject("data") : resp);
        return data == null ? null : data.getString("id");
    }

    // ===================== 实验对比（Dataset Run / RunItem / Score） =====================

    /** 创建 Dataset Run（一轮实验），返回 runId */
    public String createDatasetRun(String name, String description) {
        JSONObject body = new JSONObject();
        body.put("name", name);
        body.put("description", description == null ? "" : description);
        JSONObject resp = postForJson(properties.getUrl() + "/api/public/dataset-runs", body);
        JSONObject data = resp == null ? null : (resp.containsKey("data") ? resp.getJSONObject("data") : resp);
        return data == null ? null : data.getString("id");
    }

    /** 关联 run-item：trace ↔ dataset item（Run 对比的数据组织单元） */
    public void createDatasetRunItem(String datasetRunId, String datasetItemId, String traceId) {
        JSONObject body = new JSONObject();
        body.put("datasetRunId", datasetRunId);
        body.put("datasetItemId", datasetItemId);
        body.put("traceId", traceId);
        postForJson(properties.getUrl() + "/api/public/dataset-run-items", body);
    }

    /**
     * 回写评分（trace 级；BOOLEAN 传 0/1，NUMBER 传数值）
     *
     * @param name 指标名（intent_hit/recall_hit/keyword_hit/l0_hit/cost_ms...）
     */
    public void createScore(String traceId, String name, double value, String dataType, String comment) {
        JSONObject body = new JSONObject();
        body.put("traceId", traceId);
        body.put("name", name);
        body.put("value", value);
        body.put("dataType", dataType);
        if (StringUtils.hasText(comment)) {
            body.put("comment", comment);
        }
        try {
            langfuseRestTemplate.exchange(properties.getUrl() + "/api/public/scores",
                    HttpMethod.POST, new HttpEntity<>(body.toJSONString(), headers()), String.class);
        } catch (Exception e) {
            throw new BusinessException("Langfuse score 回写失败: " + e.getMessage());
        }
    }

    // ===================== HTTP 基础 =====================

    /** PATCH 专用模板（HttpComponents 工厂；默认 SimpleClientHttpRequestFactory 报 Invalid HTTP method: PATCH） */
    private volatile org.springframework.web.client.RestTemplate patchTemplate;

    private synchronized org.springframework.web.client.RestTemplate patchTemplate() {
        if (patchTemplate == null) {
            org.apache.http.impl.client.CloseableHttpClient httpClient =
                    org.apache.http.impl.client.HttpClients.createDefault();
            org.springframework.http.client.HttpComponentsClientHttpRequestFactory factory =
                    new org.springframework.http.client.HttpComponentsClientHttpRequestFactory(httpClient);
            patchTemplate = new org.springframework.web.client.RestTemplate(factory);
        }
        return patchTemplate;
    }

    private JSONObject getForJson(String url) {
        try {
            org.springframework.http.ResponseEntity<String> resp = langfuseRestTemplate.exchange(
                    url, HttpMethod.GET, new HttpEntity<>(headers()), String.class);
            return StringUtils.hasText(resp.getBody()) ? JSON.parseObject(resp.getBody()) : null;
        } catch (Exception e) {
            throw new BusinessException("Langfuse GET 失败: " + url + " → " + e.getMessage());
        }
    }

    private JSONObject postForJson(String url, JSONObject body) {
        try {
            org.springframework.http.ResponseEntity<String> resp = langfuseRestTemplate.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(body.toJSONString(), headers()), String.class);
            return StringUtils.hasText(resp.getBody()) ? JSON.parseObject(resp.getBody()) : null;
        } catch (Exception e) {
            throw new BusinessException("Langfuse POST 失败: " + url + " → " + e.getMessage());
        }
    }

    private String urlEncode(String raw) {
        try {
            return java.net.URLEncoder.encode(raw, "UTF-8");
        } catch (Exception e) {
            return raw;
        }
    }
}