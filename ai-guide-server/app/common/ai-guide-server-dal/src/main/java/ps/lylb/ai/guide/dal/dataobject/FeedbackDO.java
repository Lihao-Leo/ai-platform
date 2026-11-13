package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 用户反馈 DO，表: ews_ai_feedback（差评采集数据源；trace_id 幂等） */
@Data
@TableName("ews_ai_feedback")
public class FeedbackDO {

    @TableField("id")
    private Long id;

    @TableField("trace_id")
    private String traceId;

    @TableField("session_id")
    private String sessionId;

    @TableField("user_id")
    private String userId;

    @TableField("store_code")
    private String storeCode;

    /** 反馈: 1=差评 -1=赞 */
    @TableField("rating")
    private Integer rating;

    @TableField("reason")
    private String reason;

    @TableField("comment")
    private String comment;

    /** judge 复核结论 1=确认差 0=误判 NULL=未复核 */
    @TableField("judge_score")
    private Integer judgeScore;

    @TableField("create_by")
    private String createBy;

    @TableField("create_time")
    private LocalDateTime createTime;
}
