package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BasePageRequest;

/**
 * 分级路由规则分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RouteRulePageRequest extends BasePageRequest {

    private static final long serialVersionUID = 1L;

    private String ruleName;

    private String matchType;

    private Integer enabled;
}
