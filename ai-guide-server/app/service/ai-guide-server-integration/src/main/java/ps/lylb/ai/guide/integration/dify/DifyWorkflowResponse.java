package ps.lylb.ai.guide.integration.dify;

import lombok.Data;

import java.io.Serializable;

/**
 * Dify 工作流执行响应（blocking）
 */
@Data
public class DifyWorkflowResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** workflow_run_id */
    private String workflowRunId;

    /** 执行状态: succeeded/failed/stopped */
    private String status;

    /** 生成的回答文本（data.outputs.answer） */
    private String answer;

    /** token 用量（观测上报用） */
    private Integer totalTokens;
}
