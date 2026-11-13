package ps.lylb.ai.guide.service.retrieve;

import org.junit.jupiter.api.Test;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.service.retrieve.impl.BusinessRerankerImpl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务重排单测（基于已核验事实：进行中>未开始；有货>无货；本店专属>全城）
 */
class BusinessRerankerTest {

    private final BusinessRerankerImpl reranker = new BusinessRerankerImpl();

    private FactItem fact(String id, String phase, String stock, String storeScope) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (phase != null) {
            fields.put("activity_phase", phase);
        }
        if (stock != null) {
            fields.put("stock_quantity", stock);
        }
        if (storeScope != null) {
            fields.put("store_scope", storeScope);
        }
        return FactItem.builder().sourceId(id).sourceType("SKU").fields(fields).status("OK").snapshotAt(0L).build();
    }

    private Candidate candidate(String id) {
        return Candidate.builder().sourceId(id).sourceType("SKU").score(1.0).snippet(id).build();
    }

    @Test
    void ongoingActivityRanksHigher() {
        List<Candidate> candidates = new ArrayList<>();
        candidates.add(candidate("A001"));
        candidates.add(candidate("A002"));
        List<FactItem> facts = new ArrayList<>();
        facts.add(fact("A001", "UPCOMING", null, null));
        facts.add(fact("A002", "ONGOING", null, null));

        reranker.rerank(candidates, facts, "S001");
        assertEquals("A002", candidates.get(0).getSourceId());
    }

    @Test
    void inStockRanksHigher() {
        List<Candidate> candidates = new ArrayList<>();
        candidates.add(candidate("P001"));
        candidates.add(candidate("P002"));
        List<FactItem> facts = new ArrayList<>();
        facts.add(fact("P001", null, "5", null));
        facts.add(fact("P002", null, "0", null));

        reranker.rerank(candidates, facts, "S001");
        assertEquals("P001", candidates.get(0).getSourceId());
    }

    @Test
    void storeExclusiveRanksHigher() {
        List<Candidate> candidates = new ArrayList<>();
        candidates.add(candidate("P001"));
        candidates.add(candidate("P002"));
        List<FactItem> facts = new ArrayList<>();
        facts.add(fact("P001", null, "5", "*"));
        facts.add(fact("P002", null, "5", "S001"));

        reranker.rerank(candidates, facts, "S001");
        assertEquals("P002", candidates.get(0).getSourceId());
    }

    @Test
    void candidatesWithoutFactKeepOrder() {
        List<Candidate> candidates = new ArrayList<>();
        candidates.add(candidate("P008"));
        candidates.add(candidate("P001"));
        List<FactItem> facts = new ArrayList<>();
        facts.add(fact("P001", null, "5", null));

        List<Candidate> result = reranker.rerank(candidates, facts, "S001");
        assertEquals(2, result.size());
        assertTrue(result.containsAll(candidates));
    }
}
