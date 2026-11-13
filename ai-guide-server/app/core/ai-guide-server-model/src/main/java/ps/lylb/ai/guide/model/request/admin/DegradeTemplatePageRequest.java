package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BasePageRequest;

/**
 * 降级模板分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DegradeTemplatePageRequest extends BasePageRequest {

    private static final long serialVersionUID = 1L;

    private String templateName;

    private String scene;

    private Integer enabled;
}
