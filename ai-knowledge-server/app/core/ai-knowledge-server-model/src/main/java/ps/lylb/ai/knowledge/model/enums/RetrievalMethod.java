package ps.lylb.ai.knowledge.model.enums;

/**
 * 检索模式常量
 */
public final class RetrievalMethod {

    private RetrievalMethod() {}

    /** 关键词检索 */
    public static final String KEYWORD_SEARCH = "keyword_search";
    /** 语义检索 */
    public static final String SEMANTIC_SEARCH = "semantic_search";
    /** 全文检索 */
    public static final String FULL_TEXT_SEARCH = "full_text_search";
    /** 混合检索 */
    public static final String HYBRID_SEARCH = "hybrid_search";
}
