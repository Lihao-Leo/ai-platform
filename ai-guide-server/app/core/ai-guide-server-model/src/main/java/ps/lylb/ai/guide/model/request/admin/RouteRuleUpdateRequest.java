package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 分级路由规则更新请求（id必填，其余可选）
 */
@Data
public class RouteRuleUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "id不能为空")
    private Long id;

    private String ruleName;

    private String matchType;

    private String matchValue;

    private String targetGrade;

    private Integer priority;

    private Integer enabled;

    private String remark;
}
