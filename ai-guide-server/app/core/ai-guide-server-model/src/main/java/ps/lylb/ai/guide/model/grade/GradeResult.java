package ps.lylb.ai.guide.model.grade;

import lombok.Data;

import java.io.Serializable;

/**
 * 请求分级结果（L1 规则 + L2 意图信号）
 */
@Data
public class GradeResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 分级：A/B/C */
    private String grade;

    /** 分级依据：FAQ_HIT/KEYWORD/SLOT_MENTIONED/INTENT_DEFAULT/FALLBACK */
    private String reason;

    /** 命中的规则ID */
    private Long ruleId;
}
