package ps.lylb.ai.guide.model.request.admin;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BasePageRequest;

/**
 * 意图配置分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class IntentConfigPageRequest extends BasePageRequest {

    private static final long serialVersionUID = 1L;

    /** 意图编码模糊搜索 */
    private String intentCode;

    /** 意图名称模糊搜索 */
    private String intentName;

    /** 启用状态过滤 */
    private Integer enabled;
}
