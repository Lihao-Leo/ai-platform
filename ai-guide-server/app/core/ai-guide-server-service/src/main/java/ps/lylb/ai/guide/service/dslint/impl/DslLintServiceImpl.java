package ps.lylb.ai.guide.service.dslint.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.Yaml;
import ps.lylb.ai.guide.model.request.admin.DslLintRequest;
import ps.lylb.ai.guide.model.response.DslLintResponse;
import ps.lylb.ai.guide.service.dslint.DslLintService;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * Dify DSL 静态检查实现
 * 解析 Dify app DSL（app.workflow.graph.nodes），按 data.type 统计节点构成：
 * llm / knowledge-retrieval / http-request / tool / code / if-else / start / end / answer / question-classifier 等
 */
@Slf4j
@Service
public class DslLintServiceImpl implements DslLintService {

    private static final int MAX_TOTAL_NODES = 6;

    @Resource
    private Yaml yamlParser;

    @Override
    @SuppressWarnings("unchecked")
    public DslLintResponse lint(DslLintRequest request) {
        DslLintResponse response = new DslLintResponse();
        Map<String, Object> root;
        try {
            root = yamlParser.load(request.getDslYaml());
        } catch (Exception e) {
            throw new BusinessException("DSL解析失败: " + e.getMessage());
        }
        if (root == null) {
            throw new BusinessException("DSL内容为空");
        }
        Map<String, Object> graph = extractGraph(root);
        if (graph == null) {
            response.setPassed(false);
            response.getViolations().add("未找到 app.workflow.graph 结构，非 Dify 工作流 DSL");
            return response;
        }
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) graph.get("nodes");
        if (nodes == null || nodes.isEmpty()) {
            response.setPassed(false);
            response.getViolations().add("工作流无节点");
            return response;
        }
        response.setNodeCount(nodes.size());
        for (Map<String, Object> node : nodes) {
            String type = extractNodeType(node);
            switch (type) {
                case "llm":
                    response.setLlmCount(response.getLlmCount() + 1);
                    break;
                case "knowledge-retrieval":
                    response.setRetrievalCount(response.getRetrievalCount() + 1);
                    break;
                case "http-request":
                    response.setHttpCount(response.getHttpCount() + 1);
                    break;
                default:
                    break;
            }
        }
        // R5 门禁规则
        if (response.getLlmCount() != 1) {
            response.getViolations().add("LLM 节点数必须为 1，当前=" + response.getLlmCount());
        }
        if (response.getRetrievalCount() > 0) {
            response.getViolations().add("检索节点必须为 0（检索已收归 L3 平台层），当前=" + response.getRetrievalCount());
        }
        if (response.getHttpCount() > 0) {
            response.getViolations().add("外部 HTTP 节点必须为 0（取数已收归 L3.5 核验层），当前=" + response.getHttpCount());
        }
        if (response.getNodeCount() > MAX_TOTAL_NODES) {
            response.getViolations().add("节点总数超限（≤6），当前=" + response.getNodeCount());
        }
        boolean hasStart = hasNodeType(nodes, "start");
        if (!hasStart) {
            response.getViolations().add("缺少开始节点");
        }
        response.setPassed(response.getViolations().isEmpty());
        log.info("DSL静态检查: passed={}, nodes={}, llm={}, retrieval={}, http={}, violations={}",
                response.isPassed(), response.getNodeCount(), response.getLlmCount(),
                response.getRetrievalCount(), response.getHttpCount(), response.getViolations().size());
        return response;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractGraph(Map<String, Object> root) {
        Object app = root.get("app");
        if (app instanceof Map) {
            Object workflow = ((Map<String, Object>) app).get("workflow");
            if (workflow instanceof Map) {
                Object graph = ((Map<String, Object>) workflow).get("graph");
                if (graph instanceof Map) {
                    return (Map<String, Object>) graph;
                }
            }
        }
        // 兼容直接暴露 graph 的格式
        Object graph = root.get("graph");
        return graph instanceof Map ? (Map<String, Object>) graph : null;
    }

    private String extractNodeType(Map<String, Object> node) {
        Object data = node.get("data");
        if (data instanceof Map) {
            Object type = ((Map<String, Object>) data).get("type");
            if (type != null) {
                return String.valueOf(type);
            }
        }
        Object type = node.get("type");
        return type == null ? "" : String.valueOf(type);
    }

    private boolean hasNodeType(List<Map<String, Object>> nodes, String type) {
        for (Map<String, Object> node : nodes) {
            if (type.equals(extractNodeType(node))) {
                return true;
            }
        }
        return false;
    }
}
