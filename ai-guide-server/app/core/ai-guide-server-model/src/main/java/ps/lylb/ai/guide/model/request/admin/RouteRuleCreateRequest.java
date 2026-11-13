package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 分级路由规则创建请求
 */
@Data
public class RouteRuleCreateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "规则名称不能为空")
    @Size(max = 64, message = "规则名称长度不能超过64")
    private String ruleName;

    /** 匹配类型：INTENT/SLOT/KEYWORD */
    @NotBlank(message = "匹配类型不能为空")
    private String matchType;

    @NotBlank(message = "匹配值不能为空")
    @Size(max = 512, message = "匹配值长度不能超过512")
    private String matchValue;

    /** 目标分级 A/B/C */
    @NotBlank(message = "目标分级不能为空")
    private String targetGrade;

    private Integer priority;

    private Integer enabled;

    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;
}
