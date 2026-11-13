package ps.lylb.ai.guide.integration.dify;

import lombok.Data;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * Dify 工作流执行请求（POST /v1/workflows/run）
 * inputs 携带 facts 包（answer_ground 唯一事实来源 + forbidden_topics + disclaimer + excluded）
 */
@Data
public class DifyWorkflowRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 工作流 inputs：facts_ground/forbidden_topics/disclaimer/answer_style/user_content 等 */
    private Map<String, Object> inputs = new HashMap<>();

    /** 响应模式：blocking（导购场景短话术，阻塞一次拿全） */
    private String responseMode = "blocking";

    /** 终端用户标识（Langfuse trace user 映射） */
    private String user;

    public Map<String, Object> buildBody() {
        Map<String, Object> body = new HashMap<>();
        body.put("inputs", inputs);
        body.put("response_mode", responseMode);
        body.put("user", user);
        return body;
    }
}
