package ps.lylb.ai.guide.service.retrieve.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.integration.retrieve.CandidateProvider;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;
import ps.lylb.ai.guide.service.retrieve.RetrievalService;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * L3 检索编排实现
 * 双路串行召回（harness 禁主链路 future 阻塞；ES+Milvus 各约120ms，合计仍在 L3 280ms 预算内）
 * RRF 融合：score = Σ 1/(k + rank_i)，k 默认 60
 * 通道故障：Milvus 不可用退化为 ES 单路（L4 检索降级信号由上层结合存活率判定）
 */
@Slf4j
@Service
public class RetrievalServiceImpl implements RetrievalService {

    @Value("${guide.retrieval.rrf-k:60}")
    private int rrfK;

    @Resource
    private List<CandidateProvider> candidateProviders;

    /** 最近一次检索是否发生通道退化 */
    private final ThreadLocal<Boolean> lastDegraded = ThreadLocal.withInitial(() -> Boolean.FALSE);

    @Override
    public List<Candidate> retrieve(RetrievalQuery query) {
        return fuse(query, null, query.getPoolN());
    }

    @Override
    public List<Candidate> retrieveNextBatch(RetrievalQuery query, List<String> excludeIds, int batchN) {
        return fuse(query, excludeIds, batchN);
    }

    @Override
    public boolean isDegradedLastRetrieve() {
        return Boolean.TRUE.equals(lastDegraded.get());
    }

    private List<Candidate> fuse(RetrievalQuery query, List<String> excludeIds, int poolN) {
        boolean degraded = false;
        // 串行双路召回
        Map<String, ChannelRanking> rankings = new HashMap<>();
        for (CandidateProvider provider : candidateProviders) {
            try {
                RetrievalQuery channelQuery = copyWithExclude(query, excludeIds);
                List<Candidate> hits = provider.retrieve(channelQuery);
                ChannelRanking ranking = new ChannelRanking();
                for (int rank = 0; rank < hits.size(); rank++) {
                    Candidate candidate = hits.get(rank);
                    ranking.rankings.put(candidate.getSourceId(), rank + 1);
                    ranking.candidates.put(candidate.getSourceId(), candidate);
                }
                rankings.put(provider.channel(), ranking);
            } catch (Exception e) {
                log.error("检索通道异常，退化单路: channel={}, {}", provider.channel(), e.getMessage());
                degraded = true;
            }
        }
        if (rankings.size() < candidateProviders.size()) {
            degraded = true;
        }
        lastDegraded.set(degraded);
        // RRF 融合
        Map<String, Double> fusedScore = new HashMap<>();
        Map<String, Integer> channelHits = new HashMap<>();
        for (ChannelRanking ranking : rankings.values()) {
            for (Map.Entry<String, Integer> entry : ranking.rankings.entrySet()) {
                fusedScore.merge(entry.getKey(), 1.0 / (rrfK + entry.getValue()), Double::sum);
                channelHits.merge(entry.getKey(), 1, Integer::sum);
            }
        }
        List<Candidate> fused = new ArrayList<>();
        for (Map.Entry<String, Double> entry : fusedScore.entrySet()) {
            Candidate template = null;
            for (ChannelRanking ranking : rankings.values()) {
                Candidate c = ranking.candidates.get(entry.getKey());
                if (c != null) {
                    template = c;
                    break;
                }
            }
            if (template == null) {
                continue;
            }
            fused.add(Candidate.builder()
                    .sourceId(template.getSourceId())
                    .sourceType(template.getSourceType())
                    .score(entry.getValue())
                    .snippet(template.getSnippet())
                    .build());
        }
        fused.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        if (fused.size() > poolN) {
            fused = fused.subList(0, poolN);
        }
        log.debug("RRF融合: channels={}, pool={}", rankings.keySet(), fused.size());
        return fused;
    }

    private RetrievalQuery copyWithExclude(RetrievalQuery source, List<String> excludeIds) {
        RetrievalQuery copy = new RetrievalQuery();
        copy.setRewrittenQuery(source.getRewrittenQuery());
        copy.setStoreCode(source.getStoreCode());
        copy.setSlots(source.getSlots());
        copy.setMentionedIds(source.getMentionedIds());
        copy.setEsTopN(source.getEsTopN());
        copy.setMilvusTopN(source.getMilvusTopN());
        copy.setPoolN(source.getPoolN());
        if (excludeIds != null && !excludeIds.isEmpty()) {
            Set<String> merged = new HashSet<>(excludeIds);
            copy.setExcludeIds(new ArrayList<>(merged));
        }
        return copy;
    }

    /** 单通道排名 */
    private static class ChannelRanking {
        private final Map<String, Integer> rankings = new HashMap<>();
        private final Map<String, Candidate> candidates = new HashMap<>();
    }
}
