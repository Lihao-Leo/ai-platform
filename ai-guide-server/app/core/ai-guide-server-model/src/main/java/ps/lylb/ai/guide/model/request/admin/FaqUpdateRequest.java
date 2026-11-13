package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * FAQ 更新请求（id必填，其余可选）
 */
@Data
public class FaqUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "id不能为空")
    private Long id;

    private String question;

    private String answer;

    private String intentCode;

    private String storeCode;

    private Integer enabled;
}
