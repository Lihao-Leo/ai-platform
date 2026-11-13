package ps.lylb.ai.guide.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.guide.model.BaseDO;

/**
 * 会话状态 DO
 * 表: ews_ai_chat_session
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_chat_session")
public class ChatSessionDO extends BaseDO {

    /** 会话ID */
    @TableField("session_id")
    private String sessionId;

    /** 终端用户ID */
    @TableField("user_id")
    private String userId;

    /** 门店号 */
    @TableField("store_code")
    private String storeCode;

    /** 渠道: WECOM */
    @TableField("channel")
    private String channel;

    /** 对话轮数 */
    @TableField("turn_count")
    private Integer turnCount;

    /** 最近意图编码 */
    @TableField("last_intent")
    private String lastIntent;

    /** 最近槽位JSON */
    @TableField("last_slots")
    private String lastSlots;

    /** 最近引用商品ID列表JSON(复述必核验) */
    @TableField("last_refer_ids")
    private String lastReferIds;

    /** 最近回复类型 */
    @TableField("last_reply_type")
    private String lastReplyType;

    /** 最近消息ID */
    @TableField("last_message_id")
    private String lastMessageId;

    /** 状态: 0-关闭 1-进行中 */
    @TableField("status")
    private Integer status;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
