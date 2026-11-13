package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 降级模板更新请求（id必填，其余可选）
 */
@Data
public class DegradeTemplateUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "id不能为空")
    private Long id;

    private String templateName;

    private String scene;

    private String content;

    private Integer locked;

    private Integer enabled;

    private String remark;
}
