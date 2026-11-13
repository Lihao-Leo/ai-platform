package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 敏感词创建请求
 */
@Data
public class SensitiveWordCreateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "敏感词不能为空")
    @Size(max = 64, message = "敏感词长度不能超过64")
    private String word;

    /** 词类：POLITICS/PORN/VIOLENCE/GAMBLING/CUSTOM */
    @Size(max = 32, message = "词类长度不能超过32")
    private String category;

    private Integer enabled;

    @Size(max = 255, message = "备注长度不能超过255")
    private String remark;
}
