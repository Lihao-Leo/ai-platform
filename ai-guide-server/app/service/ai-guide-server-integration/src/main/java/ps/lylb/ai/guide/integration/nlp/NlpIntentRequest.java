package ps.lylb.ai.guide.integration.nlp;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 意图小分类请求（ai-guide-nlp /v1/intent/classify）
 * candidates 随请求下发：意图配置表（词典即触发样例）→ 配置驱动，运营改词典即改模型中心向量
 * 协议为 snake_case（FastAPI/pydantic），Jackson 注解对齐
 */
@Data
public class NlpIntentRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户问题 */
    private String text;

    /** 意图类目（含触发样例） */
    private List<Candidate> candidates;

    @JsonProperty("top_k")
    private int topK = 3;

    @Data
    public static class Candidate implements Serializable {
        private static final long serialVersionUID = 1L;

        @JsonProperty("intent_code")
        private String intentCode;

        @JsonProperty("intent_name")
        private String intentName;

        private List<String> seeds;

        public Candidate() {
        }

        public Candidate(String intentCode, String intentName, List<String> seeds) {
            this.intentCode = intentCode;
            this.intentName = intentName;
            this.seeds = seeds;
        }
    }
}
