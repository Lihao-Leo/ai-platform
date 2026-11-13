package ps.lylb.ai.guide.integration.embedding.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.MilvusProperties;
import ps.lylb.ai.guide.integration.embedding.EmbeddingClient;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * Embedding Mock 实现：确定性哈希伪向量（同文本同向量，可复现）
 * 仅用于本地冒烟链路打通；真实语义检索需切换 guide.mock.embedding=false
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.embedding", havingValue = "true")
public class MockEmbeddingClient implements EmbeddingClient {

    @Resource
    private MilvusProperties milvusProperties;

    @Override
    public List<Float> embed(String text) {
        int dim = Math.max(milvusProperties.getDim(), 8);
        List<Float> vector = new ArrayList<>(dim);
        long seed = text == null ? 0L : text.hashCode();
        long state = seed == 0 ? 42L : seed;
        for (int i = 0; i < dim; i++) {
            // LCG 伪随机，确定性
            state = state * 6364136223846793005L + 1442695040888963407L;
            vector.add((state >> 33) / (float) Long.MAX_VALUE);
        }
        return vector;
    }
}
