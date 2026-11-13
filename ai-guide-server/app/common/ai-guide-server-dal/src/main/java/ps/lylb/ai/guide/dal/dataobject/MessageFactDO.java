package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

import java.time.LocalDateTime;

/**
 * 消息事实审计 DO（R4：事实可溯源覆盖率 100%）
 * 表: ews_ai_message_fact
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_message_fact")
public class MessageFactDO extends BaseDO {

    /** 企微消息ID(幂等键) */
    @TableField("message_id")
    private String messageId;

    /** 会话ID */
    @TableField("session_id")
    private String sessionId;

    /** 终端用户ID */
    @TableField("user_id")
    private String userId;

    /** 门店号 */
    @TableField("store_code")
    private String storeCode;

    /** 链路追踪ID */
    @TableField("trace_id")
    private String traceId;

    /** 事实主体ID(SKU/活动) */
    @TableField("source_id")
    private String sourceId;

    /** 主体类型: SKU/ACTIVITY/FAQ */
    @TableField("source_type")
    private String sourceType;

    /** 请求分级: A/B/C */
    @TableField("grade")
    private String grade;

    /** 核验事实JSON(字段名/值) */
    @TableField("fact_fields")
    private String factFields;

    /** 核验状态: OK/PARTIAL/UNKNOWN */
    @TableField("fact_status")
    private String factStatus;

    /** 事实快照时刻 */
    @TableField("snapshot_at")
    private LocalDateTime snapshotAt;

    /** 是否被剔除: 0-否 1-是 */
    @TableField("excluded")
    private Integer excluded;

    /** 剔除原因 */
    @TableField("exclude_reason")
    private String excludeReason;

    /** 答案是否引用: 0-否 1-是 */
    @TableField("answer_quoted")
    private Integer answerQuoted;

    /** 核验耗时(ms) */
    @TableField("verify_cost_ms")
    private Integer verifyCostMs;

    /** 核验批次ID */
    @TableField("verify_batch_id")
    private String verifyBatchId;

    /** 降级级别: L0~L5 */
    @TableField("degrade_level")
    private String degradeLevel;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
