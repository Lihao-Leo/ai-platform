package ps.lylb.ai.knowledge.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BaseDO;

/**
 * 同步失败明细 DO
 * 表: sync_fail_detail
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_sync_fail_detail")
public class SyncFailDetailDO extends BaseDO {

    /** 关联同步记录ID */
    @TableField("record_id")
    private Long recordId;

    /** 来源ID */
    @TableField("source_id")
    private String sourceId;

    /** 来源标题 */
    @TableField("source_title")
    private String sourceTitle;

    /** 失败原因 */
    @TableField("fail_reason")
    private String failReason;

    /** 状态 PENDING/RETRIED/IGNORED */
    @TableField("status")
    private String status;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
