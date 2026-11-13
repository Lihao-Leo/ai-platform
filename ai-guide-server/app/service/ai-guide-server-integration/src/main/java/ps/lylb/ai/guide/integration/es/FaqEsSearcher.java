package ps.lylb.ai.guide.integration.es;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHost;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.RestClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.integration.config.EsProperties;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * FAQ ES 检索器（FAQ 二级匹配：hash 精确未命中时的问法变体容错）
 * 索引 guide_faq：question(ik)/answer/intent_code/store_code（由 FaqService 同步写入）
 * 返回 top1 由调用方按场景使用（FAQ 直答需业务侧确认分数阈值策略）
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "faq.es-enabled", havingValue = "true", matchIfMissing = false)
public class FaqEsSearcher {

    @Resource
    private EsProperties esProperties;

    /** 变体守卫：ES 得分门槛（低于此分数不采纳变体命中） */
    @org.springframework.beans.factory.annotation.Value("${faq.es-min-score:0.9}")
    private double minScore;

    /** 变体守卫：字符包含率门槛（query 去重字符在 FAQ 标准问法中的占比下限） */
    @org.springframework.beans.factory.annotation.Value("${faq.es-min-char-overlap:0.4}")
    private double minCharOverlap;

    private volatile RestClient restClient;

    private RestClient client() {
        if (restClient == null) {
            synchronized (this) {
                if (restClient == null) {
                    HttpHost[] hosts = esProperties.getAddresses().stream()
                            .map(HttpHost::create)
                            .toArray(HttpHost[]::new);
                    restClient = RestClient.builder(hosts)
                            .setRequestConfigCallback(c -> c.setConnectTimeout(500).setSocketTimeout(1000))
                            .build();
                }
            }
        }
        return restClient;
    }

    /** FAQ 检索结果 */
    public static class FaqHit {
        public Long id;
        public String question;
        public String answer;
        public String intentCode;
        public float score;
    }

    /**
     * 问法变体检索：normalized 匹配 + 门店过滤，取 top1
     *
     * @param normalizedQuery 归一化问题（去标点/空格）
     * @param storeCode       门店（本店优先，其次全门店通用）
     */
    public FaqHit searchTop1(String normalizedQuery, String storeCode) {
        try {
            String store = storeCode == null ? "" : storeCode;
            JSONObject body = new JSONObject();
            body.put("size", 1);
            body.put("query", JSON.parseObject(
                    "{\"bool\":{"
                    + "\"must\":[{\"match\":{\"normalized\":\"" + esc(normalizedQuery) + "\"}}],"
                    + "\"filter\":[{\"bool\":{\"should\":["
                    + "{\"term\":{\"store_code\":\"" + esc(store) + "\"}},"
                    + "{\"term\":{\"store_code\":\"\"}}"
                    + "],\"minimum_should_match\":1}}]"
                    + "}}"));
            Request request = new Request("POST", "/" + esProperties.getIndexPrefix() + "faq/_search");
            request.setJsonEntity(body.toJSONString());
            Response response = client().performRequest(request);
            String bodyText = readBody(response);
            JSONObject root = JSON.parseObject(bodyText);
            JSONArray hits = root.getJSONObject("hits").getJSONArray("hits");
            if (hits == null || hits.isEmpty()) {
                return null;
            }
            JSONObject first = hits.getJSONObject(0);
            JSONObject source = first.getJSONObject("_source");
            double score = first.getFloatValue("_score");
            String faqNormalized = source.getString("normalized") == null
                    ? "" : source.getString("normalized");
            // 变体守卫（P0 修复：原实现无阈值，BM25 对任何短 query 必返回 top1，
            // "这个还有货吗"曾误命中"可以退货吗"直达退货话术）：
            // 1) 分数门槛  2) 字符包含率——变体问法的去重字符应在 FAQ 标准问法中有足够占比
            if (score < minScore || charOverlap(normalizedQuery, faqNormalized) < minCharOverlap) {
                log.debug("FAQ ES 变体守卫拦截: query={}, faq={}, score={}, overlap={}",
                        normalizedQuery, faqNormalized, score, charOverlap(normalizedQuery, faqNormalized));
                return null;
            }
            FaqHit hit = new FaqHit();
            hit.id = Long.valueOf(first.getString("_id"));
            hit.question = source.getString("question");
            hit.answer = source.getString("answer");
            hit.intentCode = source.getString("intent_code");
            hit.score = (float) score;
            return hit;
        } catch (Exception e) {
            log.warn("FAQ ES 检索失败(仅告警): {}", e.getMessage());
            return null;
        }
    }

    /**
     * 同步 FAQ 文档（upsert）
     */
    public void indexFaq(Long id, String question, String normalized, String answer,
                         String intentCode, String storeCode) {
        try {
            ensureIndex();
            Request request = new Request("PUT", "/" + esProperties.getIndexPrefix() + "faq/_doc/" + id);
            JSONObject doc = new JSONObject();
            doc.put("question", question);
            doc.put("normalized", normalized == null ? "" : normalized);
            doc.put("answer", answer);
            doc.put("intent_code", intentCode == null ? "" : intentCode);
            doc.put("store_code", storeCode == null ? "" : storeCode);
            request.setJsonEntity(doc.toJSONString());
            client().performRequest(request);
        } catch (Exception e) {
            log.warn("FAQ ES 索引失败(仅告警): id={}, {}", id, e.getMessage());
        }
    }

    /**
     * 删除 FAQ 文档
     */
    public void deleteFaq(Long id) {
        try {
            client().performRequest(new Request("DELETE",
                    "/" + esProperties.getIndexPrefix() + "faq/_doc/" + id));
        } catch (Exception e) {
            log.warn("FAQ ES 删除失败(仅告警): id={}, {}", id, e.getMessage());
        }
    }

    /**
     * 索引自检与创建（幂等）：normalized/question ik 分词，store_code/intent_code keyword
     */
    public void ensureIndex() {
        try {
            client().performRequest(new Request("HEAD",
                    "/" + esProperties.getIndexPrefix() + "faq"));
            return;
        } catch (Exception ignore) {
            // 404 → 创建
        }
        try {
            Request request = new Request("PUT", "/" + esProperties.getIndexPrefix() + "faq");
            request.setJsonEntity("{"
                    + "\"settings\":{\"number_of_shards\":1,\"number_of_replicas\":0},"
                    + "\"mappings\":{\"properties\":{"
                    + "\"question\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\",\"search_analyzer\":\"ik_smart\"},"
                    + "\"normalized\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\"},"
                    + "\"answer\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\"},"
                    + "\"intent_code\":{\"type\":\"keyword\"},"
                    + "\"store_code\":{\"type\":\"keyword\"}"
                    + "}}}");
            client().performRequest(request);
            log.info("FAQ ES 索引创建: {}faq", esProperties.getIndexPrefix());
        } catch (Exception e) {
            throw new BusinessException("FAQ ES 索引创建失败: " + e.getMessage());
        }
    }

    private String esc(String v) {
        if (v == null) {
            return "";
        }
        return v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private String readBody(Response response) throws Exception {
        try (java.io.InputStream is = response.getEntity().getContent()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @PreDestroy
    public void close() {
        if (restClient != null) {
            try {
                restClient.close();
            } catch (Exception ignore) {
            }
        }
    }
    /** 去重字符包含率：|query ∩ faq| / |query 去重字符| */
    private double charOverlap(String query, String faqNormalized) {
        if (query == null || query.isEmpty() || faqNormalized == null || faqNormalized.isEmpty()) {
            return 0;
        }
        java.util.Set<Integer> faqChars = faqNormalized.chars().boxed().collect(java.util.stream.Collectors.toSet());
        long hit = query.chars().distinct().filter(faqChars::contains).count();
        long total = query.chars().distinct().count();
        return total == 0 ? 0 : (double) hit / total;
    }
}