package ps.lylb.ai.guide.model.session;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话状态上下文
 * Redis 主存储（ai:guide:session:{sessionId}，TTL 30min），DB 异步落库
 */
@Data
public class SessionContext implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 会话ID */
    private String sessionId;

    /** 终端用户ID */
    private String userId;

    /** 门店编码 */
    private String storeCode;

    /** 渠道 */
    private String channel;

    /** 对话轮数 */
    private Integer turnCount = 0;

    /** 最近意图编码 */
    private String lastIntentCode;

    /** 最近槽位JSON（品类/功效/价格带/人群） */
    private String lastSlotsJson;

    /** 最近引用的商品ID列表（本轮复述必核验来源之一） */
    private List<String> lastReferIds = new ArrayList<>();

    /** 最近几轮用户问题（最多3条，供 LLM 改写上下文；仅 Redis 存储） */
    private java.util.List<String> recentQueries = new java.util.ArrayList<>();

    /** 最近回复类型 */
    private String lastReplyType;

    /** 最近消息ID */
    private String lastMessageId;

    /** 状态：1-进行中 0-关闭 */
    private Integer status = 1;
}
