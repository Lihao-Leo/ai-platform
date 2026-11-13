package ps.lylb.ai.guide.integration.retrieve.impl;

import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestClientBuilder;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.EsProperties;
import ps.lylb.ai.guide.integration.retrieve.CandidateProvider;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;

import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ES 检索通道（真实实现，guide.mock.es=false 时启用）
 * R3 豁免条款：status/store_scope/effective_window 仅作召回硬过滤（过滤口径保守：只剔除明确无效项），
 * 最终有效性以 L3.5 回源核验为准
 * 索引约定：{index-prefix}sku / {index-prefix}activity
 * sku 文档字段：title/brand/category/store_scope/status/sale_text
 * activity 文档字段：title/description/store_scope/status
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.es", havingValue = "false", matchIfMissing = true)
public class EsCandidateProvider implements CandidateProvider {

    @Resource
    private EsProperties esProperties;

    private volatile RestHighLevelClient client;

    private RestHighLevelClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    HttpHost[] hosts = esProperties.getAddresses().stream()
                            .map(HttpHost::create)
                            .toArray(HttpHost[]::new);
                    RestClientBuilder builder = RestClient.builder(hosts);
                    if (esProperties.getUsername() != null && !esProperties.getUsername().isEmpty()) {
                        BasicCredentialsProvider credentials = new BasicCredentialsProvider();
                        credentials.setCredentials(AuthScope.ANY,
                                new UsernamePasswordCredentials(esProperties.getUsername(), esProperties.getPassword()));
                        builder.setHttpClientConfigCallback(h -> h.setDefaultCredentialsProvider(credentials));
                    }
                    builder.setRequestConfigCallback(c -> c.setConnectTimeout(300).setSocketTimeout(800));
                    this.client = new RestHighLevelClient(builder);
                }
            }
        }
        return client;
    }

    @Override
    public String channel() {
        return "ES";
    }

    @Override
    public List<Candidate> retrieve(RetrievalQuery query) {
        List<Candidate> candidates = new ArrayList<>();
        candidates.addAll(searchSku(query));
        candidates.addAll(searchActivity(query));
        candidates.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        if (candidates.size() > query.getEsTopN()) {
            candidates = candidates.subList(0, query.getEsTopN());
        }
        log.debug("ES召回: query=\"{}\", hits={}", query.getRewrittenQuery(), candidates.size());
        return candidates;
    }

    private List<Candidate> searchSku(RetrievalQuery query) {
        BoolQueryBuilder bool = QueryBuilders.boolQuery();
        bool.must(QueryBuilders.multiMatchQuery(query.getRewrittenQuery(), "title", "brand", "category", "sale_text"));
        // 门店硬过滤：store_scope="*" 或含本店
        bool.filter(QueryBuilders.boolQuery()
                .should(QueryBuilders.termQuery("store_scope", "*"))
                .should(QueryBuilders.termQuery("store_scope", query.getStoreCode()))
                .minimumShouldMatch(1));
        // 状态过滤（保守口径：只剔除明确无效；兼容中英文数据约定，
        // 本地索引实测 status 含 ""/已结束/已暂停/进行中，正向匹配 ON_SALE 会漏杀全部文档）
        bool.mustNot(QueryBuilders.termsQuery("status", "OFF_SALE", "OFF_SHELF", "已结束", "已暂停", "ENDED"));
        // 排除补检轮次已核验的 ID
        excludeIds(bool, query.getExcludeIds());
        SearchSourceBuilder source = new SearchSourceBuilder().query(bool).size(query.getEsTopN());
        return search(esProperties.getIndexPrefix() + "sku", source);
    }

    private List<Candidate> searchActivity(RetrievalQuery query) {
        BoolQueryBuilder bool = QueryBuilders.boolQuery();
        bool.must(QueryBuilders.multiMatchQuery(query.getRewrittenQuery(), "title", "description"));
        bool.filter(QueryBuilders.boolQuery()
                .should(QueryBuilders.termQuery("store_scope", "*"))
                .should(QueryBuilders.termQuery("store_scope", query.getStoreCode()))
                .minimumShouldMatch(1));
        // 保守口径：只剔除明确已结束（兼容中英文数据约定）
        bool.mustNot(QueryBuilders.termsQuery("status", "已结束", "ENDED"));
        excludeIds(bool, query.getExcludeIds());
        SearchSourceBuilder source = new SearchSourceBuilder().query(bool).size(query.getEsTopN());
        return search(esProperties.getIndexPrefix() + "activity", source);
    }

    private void excludeIds(BoolQueryBuilder bool, List<String> excludeIds) {
        if (excludeIds != null && !excludeIds.isEmpty()) {
            bool.filter(QueryBuilders.boolQuery().mustNot(QueryBuilders.termsQuery("_id", excludeIds)));
        }
    }

    private List<Candidate> search(String index, SearchSourceBuilder source) {
        List<Candidate> candidates = new ArrayList<>();
        try {
            SearchRequest request = new SearchRequest(index).source(source);
            SearchResponse response = client().search(request, RequestOptions.DEFAULT);
            for (SearchHit hit : response.getHits().getHits()) {
                Map<String, Object> doc = hit.getSourceAsMap();
                Candidate candidate = Candidate.builder()
                        .sourceId(hit.getId())
                        .sourceType(index.endsWith("activity") ? "ACTIVITY" : "SKU")
                        .score((double) hit.getScore())
                        .snippet(String.valueOf(doc.getOrDefault("title", "")))
                        .build();
                candidates.add(candidate);
            }
        } catch (IOException e) {
            // 检索通道异常不抛断链路：上层 RetrievalService 做降级
            log.error("ES检索失败: index={}, {}", index, e.getMessage());
        }
        return candidates;
    }

    @PreDestroy
    public void close() {
        if (client != null) {
            try {
                client.close();
            } catch (IOException e) {
                log.warn("ES客户端关闭失败: {}", e.getMessage());
            }
        }
    }
}
