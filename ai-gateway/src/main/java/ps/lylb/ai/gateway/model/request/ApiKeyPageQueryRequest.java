package ps.lylb.ai.gateway.model.request;

import lombok.Data;

/**
 * API Key 分页查询请求
 */
@Data
public class ApiKeyPageQueryRequest {

    /** 页码，默认1 */
    private Integer pageNum = 1;

    /** 每页条数，默认10 */
    private Integer pageSize = 10;

    /** 搜索关键字（匹配callerName） */
    private String keyword;
}
