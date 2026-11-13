package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 意图配置创建请求
 */
@Data
public class IntentConfigCreateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "意图编码不能为空")
    @Size(max = 32, message = "意图编码长度不能超过32")
    private String intentCode;

    @NotBlank(message = "意图名称不能为空")
    @Size(max = 64, message = "意图名称长度不能超过64")
    private String intentName;

    /** 命中词典(分号分隔) */
    @Size(max = 2048, message = "keywords长度不能超过2048")
    private String keywords;

    private Integer priority;

    /** 默认分级 A/B/C */
    @NotBlank(message = "默认分级不能为空")
    private String defaultGrade;

    private Integer searchRequired;

    private Integer verifyRequired;

    private Integer enabled;

    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;
}
