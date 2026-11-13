package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 意图配置更新请求（id必填，其余可选，支持部分更新）
 */
@Data
public class IntentConfigUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "id不能为空")
    private Long id;

    private String intentName;

    private String keywords;

    private Integer priority;

    private String defaultGrade;

    private Integer searchRequired;

    private Integer verifyRequired;

    private Integer enabled;

    private String remark;
}
