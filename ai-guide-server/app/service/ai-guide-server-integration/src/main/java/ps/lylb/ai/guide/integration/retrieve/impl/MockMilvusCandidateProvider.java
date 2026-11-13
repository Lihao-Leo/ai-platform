package ps.lylb.ai.guide.integration.retrieve.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.GuideMockProperties;
import ps.lylb.ai.guide.integration.embedding.EmbeddingClient;
import ps.lylb.ai.guide.integration.mock.MockFactDataHolder;
import ps.lylb.ai.guide.integration.retrieve.CandidateProvider;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Milvus 通道 Mock 实现：query 与文档标题 2-gram 重叠度作相似度；
 * 返回与 ES 通道差异化的候选集合（模拟语义通道补充）。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.milvus", havingValue = "true")
public class MockMilvusCandidateProvider implements CandidateProvider {

    @Resource
    private GuideMockProperties mockProperties;

    @Resource
    private EmbeddingClient embeddingClient;

    @Override
    public String channel() {
        return "MILVUS";
    }

    @Override
    public List<Candidate> retrieve(RetrievalQuery query) {
        if (mockProperties.getDelayMs() > 0) {
            try {
                Thread.sleep(mockProperties.getDelayMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        // 触发 embedding 通道（保持 mock 全链路一致）
        embeddingClient.embed(query.getRewrittenQuery() == null ? "" : query.getRewrittenQuery());
        String text = query.getRewrittenQuery() == null ? "" : query.getRewrittenQuery();
        List<Candidate> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ps.lylb.ai.guide.integration.fact.ProductFact product : MockFactDataHolder.allProducts()) {
            double score = semanticScore(text, product.getTitle());
            if (score > 0.2) {
                seen.add(product.getSkuId());
                result.add(Candidate.builder()
                        .sourceId(product.getSkuId())
                        .sourceType("SKU")
                        .score(score)
                        .snippet(product.getTitle())
                        .build());
            }
        }
        for (ps.lylb.ai.guide.integration.fact.ActivityFact activity : MockFactDataHolder.allActivities()) {
            double score = semanticScore(text, activity.getTitle() + activity.getDescription());
            if (score > 0.2 && !seen.contains(activity.getActivityId())) {
                result.add(Candidate.builder()
                        .sourceId(activity.getActivityId())
                        .sourceType("ACTIVITY")
                        .score(score)
                        .snippet(activity.getTitle())
                        .build());
            }
        }
        result.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        List<Candidate> top = result.size() > query.getMilvusTopN() ? result.subList(0, query.getMilvusTopN()) : result;
        log.debug("MockMilvus召回: query=\"{}\", hits={}", text, top.size());
        return new ArrayList<>(top);
    }

    private double semanticScore(String query, String doc) {
        if (query.isEmpty() || doc.isEmpty()) {
            return 0;
        }
        Set<String> queryGrams = new HashSet<>();
        for (int i = 0; i + 2 <= query.length(); i++) {
            queryGrams.add(query.substring(i, i + 2));
        }
        if (queryGrams.isEmpty()) {
            return 0;
        }
        int hits = 0;
        for (int i = 0; i + 2 <= doc.length(); i++) {
            if (queryGrams.contains(doc.substring(i, i + 2))) {
                hits++;
            }
        }
        int docGrams = Math.max(doc.length() - 1, 1);
        return (double) hits / (queryGrams.size() + docGrams - hits);
    }
}
