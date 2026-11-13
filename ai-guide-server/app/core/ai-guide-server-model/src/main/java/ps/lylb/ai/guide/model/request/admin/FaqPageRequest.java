package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BasePageRequest;

/**
 * FAQ 分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FaqPageRequest extends BasePageRequest {

    private static final long serialVersionUID = 1L;

    /** 标准问题模糊搜索 */
    private String question;

    private String intentCode;

    private Integer enabled;
}
