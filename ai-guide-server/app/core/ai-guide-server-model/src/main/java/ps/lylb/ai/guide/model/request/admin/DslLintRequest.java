package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * Dify DSL 静态检查请求（R5 发布门禁）
 */
@Data
public class DslLintRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Dify 工作流 DSL（YAML 全文） */
    @NotBlank(message = "dslYaml不能为空")
    private String dslYaml;
}
