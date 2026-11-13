package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 问答链路日志 DO（线上采集数据源；每次问答一行）
 * 表: ews_ai_trace_log（只插不改）
 */
@Data
@TableName("ews_ai_trace_log")
public class TraceLogDO {

    @TableField("id")
    private Long id;

    @TableField("trace_id")
    private String traceId;

    @TableField("question")
    private String question;

    @TableField("answer")
    private String answer;

    @TableField("grade")
    private String grade;

    @TableField("intent")
    private String intent;

    @TableField("degrade_level")
    private String degradeLevel;

    @TableField("latency_ms")
    private Integer latencyMs;

    @TableField("session_id")
    private String sessionId;

    @TableField("turn_count")
    private Integer turnCount;

    @TableField("store_code")
    private String storeCode;

    @TableField("source")
    private String source;

    /** 元数据JSON(user_id/facts数/stages摘要) */
    @TableField("metadata")
    private String metadata;

    @TableField("create_time")
    private LocalDateTime createTime;
}
