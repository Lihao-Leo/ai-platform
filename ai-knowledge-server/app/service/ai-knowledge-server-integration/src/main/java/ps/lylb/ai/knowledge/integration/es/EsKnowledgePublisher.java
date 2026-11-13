package ps.lylb.ai.knowledge.integration.es;

import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHost;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.RestClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ps.lylb.ai.knowledge.util.BusinessException;

import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * ES 知识发布器（知识生产线 → ES 关键词检索通道）
 * 与 MilvusKnowledgePublisher 同构：行粒度=主体（sourceId），索引按类型分 guide_sku / guide_activity
 * 使用低层 RestClient + _bulk ndjson（避开 HLRC 与 ES 8.x 的客户端兼容层），镜像自带 ik 分词
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "es.enabled", havingValue = "true", matchIfMissing = false)
public class EsKnowledgePublisher {

    /** 与 MilvusKnowledgePublisher.SourceDoc 同构（双写复用同一收集列表） */
    @Data
    @Builder
    public static class SourceDoc {
        private String sourceId;
        private String sourceType;
        private String storeScope;
        private String status;
        private String brandId;
        private String categoryPath;
        private List<String> chunkTexts;
    }

    @Resource
    private EsProperties esProperties;

    private volatile RestClient restClient;

    private RestClient client() {
        if (restClient == null) {
            synchronized (this) {
                if (restClient == null) {
                    HttpHost[] hosts = esProperties.getAddresses().stream()
                            .map(HttpHost::create)
                            .toArray(HttpHost[]::new);
                    restClient = RestClient.builder(hosts)
                            .setRequestConfigCallback(c -> c.setConnectTimeout(1000).setSocketTimeout(5000))
                            .build();
                }
            }
        }
        return restClient;
    }

    private static final String SKU_MAPPING =
            "{\"settings\":{\"number_of_shards\":1,\"number_of_replicas\":0},\"mappings\":{\"properties\":{\"title\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\",\"search_analyzer\":\"ik_smart\"},\"brand\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\"},\"category\":{\"type\":\"keyword\"},\"sale_text\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\"},\"store_scope\":{\"type\":\"keyword\"},\"status\":{\"type\":\"keyword\"}}}}";

    private static final String ACTIVITY_MAPPING =
            "{\"settings\":{\"number_of_shards\":1,\"number_of_replicas\":0},\"mappings\":{\"properties\":{\"title\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\",\"search_analyzer\":\"ik_smart\"},\"description\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\"},\"store_scope\":{\"type\":\"keyword\"},\"status\":{\"type\":\"keyword\"}}}}";

    /** 待发布主体（Biz 收集，字段同 Milvus SourceDoc）；分批 bulk（每批 1000 文档），字段全部安全化 */
    public void publishSources(List<SourceDoc> docs) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        ensureIndices();
        final int BATCH = 1000;
        int published = 0;
        for (int from = 0; from < docs.size(); from += BATCH) {
            List<SourceDoc> slice = docs.subList(from, Math.min(from + BATCH, docs.size()));
            StringBuilder ndjson = new StringBuilder();
            for (SourceDoc doc : slice) {
                String index = routeIndex(doc.getSourceType(), doc.getSourceId());
                ndjson.append("{\"index\":{\"_index\":\"").append(index).append("\",\"_id\":\"")
                        .append(esc(doc.getSourceId())).append("\"}}\n");
                String title = firstLine(doc.getChunkTexts());
                String saleText = String.join(" ", doc.getChunkTexts());
                ndjson.append("{")
                        .append("\"title\":\"").append(esc(truncate(title, 200))).append("\",")
                        .append("\"brand\":\"").append(esc(truncate(nullSafe(doc.getBrandId()), 60))).append("\",")
                        .append("\"category\":\"").append(esc(truncate(nullSafe(doc.getCategoryPath()), 60))).append("\",")
                        .append("\"sale_text\":\"").append(esc(truncate(saleText, 2000))).append("\",")
                        .append("\"store_scope\":\"").append(esc(safeStoreScope(doc.getStoreScope()))).append("\",")
                        .append("\"status\":\"").append(esc(truncate(nullSafe(doc.getStatus()), 16))).append("\"")
                        .append("}\n");
            }
            Request request = new Request("POST", "/_bulk");
            request.setJsonEntity(ndjson.toString());
            request.addParameter("refresh", "false");
            try {
                Response response = client().performRequest(request);
                String body = readBody(response);
                if (body.contains("\"errors\":true")) {
                    log.error("ES bulk 存在条目失败(告警): batchFrom={}, body snippet={}",
                            from, body.substring(0, Math.min(body.length(), 300)));
                } else {
                    published += slice.size();
                }
            } catch (Exception e) {
                throw new BusinessException("ES bulk 发布失败: " + e.getMessage());
            }
        }
        log.info("ES发布完成: total={}, succeeded={}", docs.size(), published);
    }

    private String safeStoreScope(String storeScope) {
        if (!StringUtils.hasText(storeScope)) {
            return "*";
        }
        return storeScope.length() > 200 ? "*" : storeScope;
    }

    /**
     * 删除主体（孤儿联动）
     */
    public void deleteSource(String sourceId, String sourceType) {
        try {
            Request request = new Request("DELETE",
                    "/" + routeIndex(sourceType, sourceId) + "/_doc/" + esc(sourceId));
            client().performRequest(request);
        } catch (Exception e) {
            log.warn("ES删除失败(仅告警): source={}, {}", sourceId, e.getMessage());
        }
    }

    /**
     * 索引自检与创建（幂等）：ik 分词 + keyword 过滤字段，与 EsCandidateProvider 查询字段对齐
     */
    public void ensureIndices() {
        createIndexIfAbsent(esProperties.getIndexPrefix() + "sku", SKU_MAPPING);
        createIndexIfAbsent(esProperties.getIndexPrefix() + "activity", ACTIVITY_MAPPING);
    }

    private void createIndexIfAbsent(String index, String mappingsJson) {
        try {
            Request head = new Request("HEAD", "/" + index);
            org.elasticsearch.client.Response resp = client().performRequest(head);
            if (resp.getStatusLine().getStatusCode() == 200) {
                return;
            }
        } catch (Exception ignore) {
            // 404 → 创建
        }
        try {
            Request request = new Request("PUT", "/" + index);
            request.setJsonEntity(mappingsJson);
            client().performRequest(request);
            log.info("ES索引创建: {}", index);
        } catch (Exception e) {
            throw new BusinessException("ES索引创建失败: " + index + ", " + e.getMessage());
        }
    }

    private String routeIndex(String sourceType, String sourceId) {
        if ("ACTIVITY".equalsIgnoreCase(sourceType)
                || (sourceId != null && sourceId.toUpperCase().startsWith("A")
                && !sourceId.toUpperCase().startsWith("AR"))) {
            return esProperties.getIndexPrefix() + "activity";
        }
        return esProperties.getIndexPrefix() + "sku";
    }

    private String firstLine(List<String> texts) {
        if (texts == null || texts.isEmpty() || !StringUtils.hasText(texts.get(0))) {
            return "";
        }
        return texts.get(0).split("\n")[0];
    }

    private String nullSafe(String v) {
        return v == null ? "" : v;
    }

    private String esc(String v) {
        if (v == null) {
            return "";
        }
        return v.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "").replace("\t", " ");
    }

    private String truncate(String text, int max) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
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
}
