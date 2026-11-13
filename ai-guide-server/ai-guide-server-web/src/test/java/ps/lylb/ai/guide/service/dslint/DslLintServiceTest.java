package ps.lylb.ai.guide.service.dslint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import ps.lylb.ai.guide.model.request.admin.DslLintRequest;
import ps.lylb.ai.guide.model.response.DslLintResponse;
import ps.lylb.ai.guide.service.dslint.impl.DslLintServiceImpl;
import ps.lylb.ai.guide.util.BusinessException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dify DSL 静态检查单测（R5 发布门禁）
 */
class DslLintServiceTest {

    private DslLintServiceImpl dslLintService;

    @BeforeEach
    void setUp() {
        dslLintService = new DslLintServiceImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(dslLintService, "yamlParser", new Yaml());
    }

    private String dsl(String... nodeTypes) {
        StringBuilder sb = new StringBuilder();
        sb.append("app:\n  workflow:\n    graph:\n      nodes:\n");
        for (int i = 0; i < nodeTypes.length; i++) {
            sb.append("        - id: node").append(i).append("\n");
            sb.append("          data:\n            type: ").append(nodeTypes[i]).append("\n");
        }
        return sb.toString();
    }

    @Test
    void fourNodeContractPasses() {
        DslLintResponse response = dslLintService.lint(new DslLintRequest() {{
            setDslYaml(dsl("start", "parameter-extractor", "if-else", "llm"));
        }});
        assertTrue(response.isPassed(), () -> "violations=" + response.getViolations());
        assertEquals(1, response.getLlmCount());
        assertEquals(4, response.getNodeCount());
    }

    @Test
    void tooManyNodesFails() {
        DslLintResponse response = dslLintService.lint(new DslLintRequest() {{
            setDslYaml(dsl("start", "parameter-extractor", "if-else", "llm", "answer", "code", "template-transform"));
        }});
        assertFalse(response.isPassed());
        assertTrue(response.getViolations().stream().anyMatch(v -> v.contains("节点总数超限")));
    }

    @Test
    void twoLlmFails() {
        DslLintResponse response = dslLintService.lint(new DslLintRequest() {{
            setDslYaml(dsl("start", "llm", "llm"));
        }});
        assertFalse(response.isPassed());
        assertTrue(response.getViolations().stream().anyMatch(v -> v.contains("LLM 节点数必须为 1")));
    }

    @Test
    void retrievalNodeFails() {
        DslLintResponse response = dslLintService.lint(new DslLintRequest() {{
            setDslYaml(dsl("start", "knowledge-retrieval", "llm"));
        }});
        assertFalse(response.isPassed());
        assertTrue(response.getViolations().stream().anyMatch(v -> v.contains("检索节点必须为 0")));
    }

    @Test
    void httpRequestNodeFails() {
        DslLintResponse response = dslLintService.lint(new DslLintRequest() {{
            setDslYaml(dsl("start", "http-request", "llm"));
        }});
        assertFalse(response.isPassed());
        assertTrue(response.getViolations().stream().anyMatch(v -> v.contains("外部 HTTP 节点必须为 0")));
    }

    @Test
    void invalidYamlThrows() {
        DslLintRequest request = new DslLintRequest();
        request.setDslYaml("app: [unclosed");
        assertThrows(BusinessException.class, () -> dslLintService.lint(request));
    }
}
