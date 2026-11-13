package ps.lylb.ai.guide.service.retrieve;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import ps.lylb.ai.guide.integration.retrieve.CandidateProvider;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;
import ps.lylb.ai.guide.service.retrieve.impl.RetrievalServiceImpl;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RRF 融合单测：score = Σ 1/(k + rank)
 */
class RrfFusionTest {

    private RetrievalServiceImpl retrievalService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        retrievalService = new RetrievalServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(retrievalService, "rrfK", 60);
    }

    @Test
    void dualChannelFusionBothHit() {
        CandidateProvider es = mock(CandidateProvider.class);
        when(es.channel()).thenReturn("ES");
        when(es.retrieve(any())).thenReturn(Arrays.asList(
                candidate("P001"), candidate("P002"), candidate("P003")));

        CandidateProvider milvus = mock(CandidateProvider.class);
        when(milvus.channel()).thenReturn("MILVUS");
        when(milvus.retrieve(any())).thenReturn(Arrays.asList(
                candidate("P002"), candidate("P001"), candidate("P009")));

        org.springframework.test.util.ReflectionTestUtils.setField(
                retrievalService, "candidateProviders", Arrays.asList(es, milvus));

        List<Candidate> fused = retrievalService.retrieve(new RetrievalQuery());
        assertEquals(4, fused.size());
        // P001/P002 双路命中应领先单路命中的 P003/P009
        List<String> top2 = fused.subList(0, 2).stream()
                .map(Candidate::getSourceId).collect(Collectors.toList());
        assertTrue(top2.contains("P001"));
        assertTrue(top2.contains("P002"));
    }

    @Test
    void degradedWhenChannelFails() {
        CandidateProvider es = mock(CandidateProvider.class);
        when(es.channel()).thenReturn("ES");
        when(es.retrieve(any())).thenReturn(Arrays.asList(candidate("P001"), candidate("P003")));

        CandidateProvider milvus = mock(CandidateProvider.class);
        when(milvus.channel()).thenReturn("MILVUS");
        when(milvus.retrieve(any())).thenThrow(new RuntimeException("milvus down"));

        org.springframework.test.util.ReflectionTestUtils.setField(
                retrievalService, "candidateProviders", Arrays.asList(es, milvus));

        List<Candidate> fused = retrievalService.retrieve(new RetrievalQuery());
        assertEquals(2, fused.size());
        assertTrue(retrievalService.isDegradedLastRetrieve());
    }

    @Test
    void poolSizeLimited() {
        CandidateProvider es = mock(CandidateProvider.class);
        when(es.channel()).thenReturn("ES");
        Candidate[] many = new Candidate[30];
        for (int i = 0; i < 30; i++) {
            many[i] = candidate("P" + (100 + i));
        }
        when(es.retrieve(any())).thenReturn(Arrays.asList(many));

        CandidateProvider milvus = mock(CandidateProvider.class);
        Mockito.doReturn("MILVUS").when(milvus).channel();
        when(milvus.retrieve(any())).thenReturn(Arrays.asList());

        org.springframework.test.util.ReflectionTestUtils.setField(
                retrievalService, "candidateProviders", Arrays.asList(es, milvus));

        RetrievalQuery query = new RetrievalQuery();
        query.setPoolN(20);
        List<Candidate> fused = retrievalService.retrieve(query);
        assertEquals(20, fused.size());
    }

    private Candidate candidate(String id) {
        return Candidate.builder().sourceId(id).sourceType("SKU").score(1.0).snippet(id).build();
    }
}
