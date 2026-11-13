package ps.lylb.ai.guide.service.dslint;

import ps.lylb.ai.guide.model.request.admin.DslLintRequest;
import ps.lylb.ai.guide.model.response.DslLintResponse;

/**
 * Dify DSL 静态检查服务（R5 发布门禁）
 * 工作流发布前静态检查节点构成，超限拒绝发布：
 * LLM 节点=1、检索节点=0、外部 HTTP 节点=0、工具/代码节点=0、节点总数≤6
 */
public interface DslLintService {

    DslLintResponse lint(DslLintRequest request);
}
