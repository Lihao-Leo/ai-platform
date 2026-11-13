package ps.lylb.ai.guide.model.intent;

import lombok.Data;

import java.io.Serializable;

/**
 * 意图识别结果（L2，规则+词典，零 LLM）
 */
@Data
public class IntentResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 意图编码（12类，配置表可扩展） */
    private String intentCode;

    /** 意图名称 */
    private String intentName;

    /** 命中得分/优先级 */
    private Integer score;

    /** 命中来源：FAQ/KEYWORD/SLOT/INTENT/DEFAULT */
    private String hitBy;

    /** 是否走默认兜底分类 */
    private Boolean fallback;
}
