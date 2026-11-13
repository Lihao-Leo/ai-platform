package ps.lylb.ai.guide.integration.retrieve;

import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;

import java.util.List;

/**
 * 检索候选通道（L3）
 * R2 铁律：检索只产候选 {sourceId, sourceType, score, snippet}，禁止返回价格/库存/状态等业务事实
 */
public interface CandidateProvider {

    /**
     * 通道标识：ES / MILVUS
     */
    String channel();

    /**
     * 召回候选
     *
     * @param query 检索查询（含硬过滤条件）
     * @return 候选列表（仅 ID 与静态片段）
     */
    List<Candidate> retrieve(RetrievalQuery query);
}
