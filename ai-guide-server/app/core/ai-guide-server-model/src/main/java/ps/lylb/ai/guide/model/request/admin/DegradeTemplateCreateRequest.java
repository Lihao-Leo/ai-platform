package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 降级模板创建请求
 */
@Data
public class DegradeTemplateCreateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "模板编码不能为空")
    @Size(max = 32, message = "模板编码长度不能超过32")
    private String templateCode;

    @NotBlank(message = "模板名称不能为空")
    @Size(max = 64, message = "模板名称长度不能超过64")
    private String templateName;

    /** 场景：L1_GENERATE/L2_VERIFY/L3_BREAKER/L4_RETRIEVE/FACT_CARD/HANDOFF/DISCLAIMER/SENSITIVE_REFUSE */
    @NotBlank(message = "使用场景不能为空")
    private String scene;

    @NotBlank(message = "模板内容不能为空")
    @Size(max = 4096, message = "模板内容长度不能超过4096")
    private String content;

    /** 是否锁定段 */
    private Integer locked;

    private Integer enabled;

    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;
}
