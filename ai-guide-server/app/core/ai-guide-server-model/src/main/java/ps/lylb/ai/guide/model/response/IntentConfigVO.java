package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;

/**
 * 意图配置 VO
 */
@Data
public class IntentConfigVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String intentCode;
    private String intentName;
    private String keywords;
    private Integer priority;
    private String defaultGrade;
    private Integer searchRequired;
    private Integer verifyRequired;
    private Integer enabled;
    private String remark;
    private Long createTime;
    private Long updateTime;
}
