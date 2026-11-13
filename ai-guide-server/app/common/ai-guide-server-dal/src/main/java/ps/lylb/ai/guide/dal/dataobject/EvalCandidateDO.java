package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

import java.time.LocalDateTime;

/** 评测候选池 DO（线上 trace 采集待标注），表: ews_ai_eval_candidate */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_eval_candidate")
public class EvalCandidateDO extends BaseDO {

    @TableField("trace_id")
    private String traceId;

    @TableField("question")
    private String question;

    @TableField("answer")
    private String answer;

    @TableField("session_id")
    private String sessionId;

    @TableField("grade")
    private String grade;

    @TableField("intent")
    private String intent;

    @TableField("degrade_level")
    private String degradeLevel;

    @TableField("latency_ms")
    private Integer latencyMs;

    @TableField("turn_count")
    private Integer turnCount;

    @TableField("sample_reason")
    private String sampleReason;

    @TableField("status")
    private String status;

    @TableField("eval_case_id")
    private Long evalCaseId;

    @TableField("collected_at")
    private LocalDateTime collectedAt;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
