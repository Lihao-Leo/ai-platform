package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/** 评测结果 DO，表: ews_ai_eval_result */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_eval_result")
public class EvalResultDO extends BaseDO {

    @TableField("batch_id")
    private String batchId;

    @TableField("case_id")
    private Long caseId;

    @TableField("dataset_run_id")
    private String datasetRunId;

    @TableField("question")
    private String question;

    @TableField("actual_intent")
    private String actualIntent;

    @TableField("intent_hit")
    private Integer intentHit;

    @TableField("recall_hit")
    private Integer recallHit;

    @TableField("keyword_hit")
    private Integer keywordHit;

    @TableField("degrade_level")
    private String degradeLevel;

    @TableField("cost_ms")
    private Integer costMs;

    @TableField("reply")
    private String reply;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
