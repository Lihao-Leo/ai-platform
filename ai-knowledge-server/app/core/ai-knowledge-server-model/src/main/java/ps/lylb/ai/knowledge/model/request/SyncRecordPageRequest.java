package ps.lylb.ai.knowledge.model.request;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BasePageRequest;

/**
 * 同步记录 - 分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SyncRecordPageRequest extends BasePageRequest {

    /** 知识库名称（模糊搜索） */
    private String datasetName;

    /** 同步状态 RUNNING/SUCCESS/FAILED */
    private String status;
}
