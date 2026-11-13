package ps.lylb.ai.guide.service.retrieve;

import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.retrieve.Candidate;

import java.util.List;

/**
 * 业务重排器（L3.5 之后执行）
 * 权威信号取自已核验事实（R4），而非索引中的滞后状态字段：
 * 进行中 > 未开始 > 已结束；在售 > 停售；本店专属 > 全城通用
 */
public interface BusinessReranker {

    /**
     * 用核验事实对存活候选重排
     *
     * @param candidates 候选（RRF 分）
     * @param facts      已核验事实
     * @param storeCode  门店编码
     * @return 重排后的候选（与存活事实一一对应）
     */
    List<Candidate> rerank(List<Candidate> candidates, List<FactItem> facts, String storeCode);
}
