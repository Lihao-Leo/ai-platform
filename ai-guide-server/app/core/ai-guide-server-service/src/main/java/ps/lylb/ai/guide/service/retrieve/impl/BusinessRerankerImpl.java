package ps.lylb.ai.guide.service.retrieve.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.service.retrieve.BusinessReranker;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务重排器实现（零 LLM，纯规则）
 * 重排分 = 归一化 RRF 分 + 状态加权 + 门店加权（权重可经配置中心调参，变更分级 L2）
 */
@Slf4j
@Service
public class BusinessRerankerImpl implements BusinessReranker {

    private static final double W_ONGOING = 3.0;
    private static final double W_UPCOMING = 2.0;
    private static final double W_ON_SALE = 1.0;
    private static final double W_IN_STOCK = 0.5;
    private static final double W_STORE_EXCLUSIVE = 1.5;

    @Override
    public List<Candidate> rerank(List<Candidate> candidates, List<FactItem> facts, String storeCode) {
        Map<String, FactItem> factMap = new HashMap<>(facts.size() * 2);
        for (FactItem fact : facts) {
            factMap.put(fact.getSourceId(), fact);
        }
        for (Candidate candidate : candidates) {
            FactItem fact = factMap.get(candidate.getSourceId());
            if (fact == null) {
                continue;
            }
            double bonus = 0;
            Map<String, String> fields = fact.getFields();
            if (fields != null) {
                // 活动档期信号（已核验）
                String phase = fields.get("activity_phase");
                if ("ONGOING".equals(phase)) {
                    bonus += W_ONGOING;
                } else if ("UPCOMING".equals(phase)) {
                    bonus += W_UPCOMING;
                }
                // 在售信号（已核验）
                String saleStatus = fields.get("sale_status");
                if ("ON_SALE".equals(saleStatus)) {
                    bonus += W_ON_SALE;
                }
                // 有货信号（已核验）
                String quantity = fields.get("stock_quantity");
                if (quantity != null && !quantity.isEmpty()) {
                    try {
                        if (Integer.parseInt(quantity) > 0) {
                            bonus += W_IN_STOCK;
                        }
                    } catch (NumberFormatException ignore) {
                        // 库存未知不加权
                    }
                }
                // 本店专属加权（已核验的门店范围）
                String storeScope = fields.get("store_scope");
                if (storeScope != null && !storeScope.isEmpty() && !"*".equals(storeScope)
                        && storeCode != null && storeScope.contains(storeCode)) {
                    bonus += W_STORE_EXCLUSIVE;
                }
            }
            candidate.setScore(candidate.getScore() + bonus);
        }
        candidates.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        log.debug("业务重排完成: candidates={}", candidates.size());
        return candidates;
    }
}
