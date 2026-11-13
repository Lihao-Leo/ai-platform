package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/** 评测用例 DO，表: ews_ai_eval_case */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_eval_case")
public class EvalCaseDO extends BaseDO {

    @TableField("case_no")
    private String caseNo;

    @TableField("question")
    private String question;

    @TableField("expected_intent")
    private String expectedIntent;

    @TableField("expected_source_ids")
    private String expectedSourceIds;

    @TableField("expected_keywords")
    private String expectedKeywords;

    @TableField("expected_output")
    private String expectedOutput;

    /** 元数据JSON(expectedGrade/expectedBehavior/turnScript/judgeCriteria/source/difficulty等) */
    @TableField("metadata")
    private String metadata;

    @TableField("store_code")
    private String storeCode;

    /** Langfuse DatasetItem ID（同步器回写，run-item 关联依赖） */
    @TableField("langfuse_item_id")
    private String langfuseItemId;

    /** 最近同步至 Langfuse 时间 */
    @TableField("langfuse_synced_at")
    private java.time.LocalDateTime langfuseSyncedAt;

    @TableField("category")
    private String category;

    @TableField("enabled")
    private Integer enabled;

    @TableField("remark")
    private String remark;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
