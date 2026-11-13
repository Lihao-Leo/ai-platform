package ps.lylb.ai.guide.service.retrieve;

import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;

import java.util.List;

/**
 * L3 检索编排服务
 * ES 硬过滤 + Milvus 语义串行双路召回 → RRF 融合 → 候选池
 * R2 铁律：只产候选，不产事实；通道故障时退化为单路（L4 检索降级由上层判定）
 */
public interface RetrievalService {

    /**
     * 双路召回 + RRF 融合
     *
     * @param query 检索查询
     * @return 融合候选池（poolN 条）
     */
    List<Candidate> retrieve(RetrievalQuery query);

    /**
     * 补检索（排除已核验 ID 取下一批）
     */
    List<Candidate> retrieveNextBatch(RetrievalQuery query, List<String> excludeIds, int batchN);

    /**
     * 通道健康状态（本次请求是否发生通道退化）
     */
    boolean isDegradedLastRetrieve();
}
