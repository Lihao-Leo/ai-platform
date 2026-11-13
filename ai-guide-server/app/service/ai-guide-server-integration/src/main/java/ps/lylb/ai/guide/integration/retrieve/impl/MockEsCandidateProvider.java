package ps.lylb.ai.guide.integration.retrieve.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.GuideMockProperties;
import ps.lylb.ai.guide.integration.mock.MockFactDataHolder;
import ps.lylb.ai.guide.integration.retrieve.CandidateProvider;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * ES 通道 Mock 实现：标题/词典包含匹配，命中词计分
 * 与 MockMilvusCandidateProvider 共用 MockFactDataHolder，保证 RRF 双路均有命中
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.es", havingValue = "true")
public class MockEsCandidateProvider implements CandidateProvider {

    @Resource
    private GuideMockProperties mockProperties;

    @Override
    public String channel() {
        return "ES";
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
        String text = query.getRewrittenQuery() == null ? "" : query.getRewrittenQuery();
        // 点名 ID：结构化直查
        List<Candidate> result = new ArrayList<>();
        if (query.getMentionedIds() != null) {
            for (String id : query.getMentionedIds()) {
                result.add(buildCandidate(id, 10.0));
            }
        }
        for (ps.lylb.ai.guide.integration.fact.ProductFact product : MockFactDataHolder.allProducts()) {
            double score = lexicalScore(text, product.getTitle() + " " + product.getBrand() + " " + product.getCategory());
            if (score > 0 && !containsId(result, product.getSkuId())) {
                result.add(buildCandidate(product.getSkuId(), score));
            }
        }
        for (ps.lylb.ai.guide.integration.fact.ActivityFact activity : MockFactDataHolder.allActivities()) {
            double score = lexicalScore(text, activity.getTitle() + " " + activity.getDescription());
            if (score > 0 && !containsId(result, activity.getActivityId())) {
                result.add(buildCandidate(activity.getActivityId(), score));
            }
        }
        result.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        List<Candidate> top = result.size() > query.getEsTopN() ? result.subList(0, query.getEsTopN()) : result;
        log.debug("MockES召回: query=\"{}\", hits={}", text, top.size());
        return new ArrayList<>(top);
    }

    private double lexicalScore(String text, String doc) {
        if (text.isEmpty()) {
            return 0;
        }
        double score = 0;
        for (String token : text.split("\\s+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (doc.contains(token)) {
                score += 1.0;
            } else {
                // 2-gram 部分命中
                int grams = 0;
                for (int i = 0; i + 2 <= token.length(); i++) {
                    if (doc.contains(token.substring(i, i + 2))) {
                        grams++;
                    }
                }
                if (grams > 0) {
                    score += 0.3 * grams;
                }
            }
        }
        return score;
    }

    private Candidate buildCandidate(String id, double score) {
        String snippet;
        String type;
        if (id.startsWith("A")) {
            ps.lylb.ai.guide.integration.fact.ActivityFact activity = MockFactDataHolder.activity(id);
            snippet = activity == null ? "" : activity.getTitle() + " " + activity.getDescription();
            type = "ACTIVITY";
        } else {
            ps.lylb.ai.guide.integration.fact.ProductFact product = MockFactDataHolder.product(id);
            snippet = product == null ? "" : product.getTitle() + " " + product.getBrand();
            type = "SKU";
        }
        return Candidate.builder().sourceId(id).sourceType(type).score(score).snippet(snippet).build();
    }

    private boolean containsId(List<Candidate> candidates, String id) {
        for (Candidate candidate : candidates) {
            if (candidate.getSourceId().equals(id)) {
                return true;
            }
        }
        return false;
    }
}
