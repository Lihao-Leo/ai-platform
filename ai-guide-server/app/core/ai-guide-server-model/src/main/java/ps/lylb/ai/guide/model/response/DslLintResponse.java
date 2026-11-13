package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Dify DSL 静态检查响应（R5：LLM=1、检索=0、HTTP=0、节点≤6）
 */
@Data
public class DslLintResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 是否通过门禁 */
    private boolean passed;

    /** 违规明细 */
    private List<String> violations = new ArrayList<>();

    /** 节点总数 */
    private int nodeCount;

    /** LLM 节点数（要求=1） */
    private int llmCount;

    /** 检索节点数（要求=0） */
    private int retrievalCount;

    /** 外部 HTTP 节点数（要求=0） */
    private int httpCount;
}
