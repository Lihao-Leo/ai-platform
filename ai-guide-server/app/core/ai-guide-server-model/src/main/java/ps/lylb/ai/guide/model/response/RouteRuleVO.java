package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;

/**
 * 分级路由规则 VO
 */
@Data
public class RouteRuleVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String ruleName;
    private String matchType;
    private String matchValue;
    private String targetGrade;
    private Integer priority;
    private Integer enabled;
    private String remark;
    private Long createTime;
    private Long updateTime;
}
