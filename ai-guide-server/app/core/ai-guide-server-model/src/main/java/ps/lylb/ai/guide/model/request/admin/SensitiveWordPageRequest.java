package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BasePageRequest;

/**
 * 敏感词分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SensitiveWordPageRequest extends BasePageRequest {

    private static final long serialVersionUID = 1L;

    /** 敏感词模糊搜索 */
    private String word;

    private String category;

    private Integer enabled;
}
