package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 敏感词更新请求（id必填，其余可选）
 */
@Data
public class SensitiveWordUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "id不能为空")
    private Long id;

    private String word;

    private String category;

    private Integer enabled;

    private String remark;
}
