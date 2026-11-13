package ps.lylb.ai.knowledge.model.request;

import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BasePageRequest;

import javax.validation.constraints.NotNull;

/**
 * 同步失败明细 - 分页查询请求
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SyncFailDetailPageRequest extends BasePageRequest {

    /** 同步记录ID（必传） */
    @NotNull(message = "同步记录ID不能为空")
    private Long recordId;
}
