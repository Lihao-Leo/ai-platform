package ps.lylb.ai.guide.service.verify;

import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.request.VerifyRequest;
import ps.lylb.ai.guide.model.response.VerifyResponse;
import ps.lylb.ai.guide.model.retrieve.Candidate;

import java.util.List;

/**
 * L3.5 事实核验服务（核心新增，R4 落地）
 * 必核验三类 ID：检索候选 Top5 + 导购点名 SKU + 上一轮复述商品
 * 判定原则：宁可少说不可错说 —— UNKNOWN 不猜测；价格缺失进 forbidden_topics；
 * 库存 0 保留商品但话术改调货；存活 0 由上层转交接（禁止生成商品答案）
 */
public interface FactsVerifyService {

    /**
     * 核验候选并产出 facts 包（注入 Dify 的唯一事实来源）
     *
     * @param candidates 候选（含点名/复述，已合并去重）
     * @param storeCode  门店编码
     * @param disclaimer 免责声明（biz 层规则缓存提供，锁定段）
     * @return facts 包（items 仅存活；excluded 剔除明细；forbiddenTopics 禁提）
     */
    FactsPackage verifyAndPackage(List<Candidate> candidates, String storeCode, String disclaimer);

    /**
     * 纯核验接口（/v1/facts/verify 对内联调用）
     */
    VerifyResponse verify(VerifyRequest request);
}
