package ps.lylb.ai.knowledge.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BaseDO;

/**
 * 知识生产线审计 DO（只插不改：配置变更/同步批次/人工操作）
 * 表: ews_ai_knowledge_audit
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_knowledge_audit")
public class KnowledgeAuditDO extends BaseDO {

    /** 审计类型: CONFIG_CHANGE/SYNC_BATCH/MANUAL_OP */
    @TableField("audit_type")
    private String auditType;

    /** 操作人(system=同步任务) */
    @TableField("operator")
    private String operator;

    /** 对象类型: CONFIG/DATASET/DOCUMENT/SOURCE */
    @TableField("object_type")
    private String objectType;

    /** 对象ID */
    @TableField("object_id")
    private String objectId;

    /** 变更前快照JSON */
    @TableField("before_json")
    private String beforeJson;

    /** 变更后快照JSON */
    @TableField("after_json")
    private String afterJson;

    /** 关联批次号(sync_record.id) */
    @TableField("batch_id")
    private String batchId;

    /** 备注 */
    @TableField("remark")
    private String remark;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
