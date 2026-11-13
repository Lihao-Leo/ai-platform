package ps.lylb.ai.guide.integration.nlp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 意图小分类响应（embedding 余弦相似度，非 LLM）
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class NlpIntentResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 命中意图编码 */
    @JsonProperty("intent_code")
    private String intentCode;

    /** 相似度得分（0~1） */
    private Double score;

    /** TopK 明细 */
    private List<ScoreItem> scores;

    /** 是否低于阈值（服务端判定，true=建议走兜底） */
    private Boolean fallback;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ScoreItem implements Serializable {
        private static final long serialVersionUID = 1L;

        @JsonProperty("intent_code")
        private String intentCode;

        private Double score;
    }
}
