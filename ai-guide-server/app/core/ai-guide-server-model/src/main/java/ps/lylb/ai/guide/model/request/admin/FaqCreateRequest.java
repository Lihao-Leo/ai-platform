package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * FAQ 创建请求
 */
@Data
public class FaqCreateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "标准问题不能为空")
    @Size(max = 512, message = "标准问题长度不能超过512")
    private String question;

    @NotBlank(message = "标准答案不能为空")
    @Size(max = 2048, message = "标准答案长度不能超过2048")
    private String answer;

    @Size(max = 32, message = "关联意图长度不能超过32")
    private String intentCode;

    /** 门店号，空为全门店通用 */
    @Size(max = 32, message = "门店号长度不能超过32")
    private String storeCode;

    private Integer enabled;
}
