package ps.lylb.ai.guide.integration.dify;

import ps.lylb.ai.guide.model.facts.FactsPackage;

/**
 * Dify 工作流客户端（L4 生成层，R5：Dify 只编排表达）
 * 契约：4 节点工作流（开始→参数提取→有无活动轻分支→LLM 生成），
 * LLM=1、检索=0、HTTP=0、节点≤6，发布前经 DslLintService 静态检查
 */
public interface DifyWorkflowClient {

    /**
     * 执行生成工作流
     *
     * @param request 请求（inputs 含 facts 包与用户问题）
     * @return 生成结果
     * @throws ps.lylb.ai.guide.util.BusinessException 超时/异常（由上层降级为模板话术）
     */
    DifyWorkflowResponse runWorkflow(DifyWorkflowRequest request);

    /**
     * 组装标准 inputs（facts 包注入规范）
     */
    DifyWorkflowRequest buildRequest(FactsPackage factsPackage, String userQuestion,
                                     String userId, String answerStyleHint);
}
