package ps.lylb.ai.guide.integration.embedding;

import java.util.List;

/**
 * Embedding 客户端（Milvus 语义召回依赖）
 */
public interface EmbeddingClient {

    /**
     * 文本向量编码
     *
     * @param text 查询文本
     * @return 向量
     */
    List<Float> embed(String text);
}
