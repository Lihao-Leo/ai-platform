package ps.lylb.ai.guide.model.retrieve;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 检索查询上下文（L3 入参）
 */
@Data
public class RetrievalQuery implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 改写后的查询（多轮指代补全后） */
    private String rewrittenQuery;

    /** 门店编码（store_scope 硬过滤） */
    private String storeCode;

    /** 槽位（品类/功效/价格带/人群 → 元数据过滤与加权） */
    private ps.lylb.ai.guide.model.intent.SlotResult slots;

    /** 必须召回的点名 ID（结构化直查通道） */
    private List<String> mentionedIds;

    /** 排除的 ID（补检索轮次去重） */
    private List<String> excludeIds;

    /** ES 召回条数 */
    private int esTopN = 20;

    /** Milvus 召回条数 */
    private int milvusTopN = 20;

    /** 融合后候选池条数 */
    private int poolN = 20;
}
