package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 导购问答响应
 */
@Data
public class ChatResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 企微消息ID */
    private String messageId;

    /** 会话ID */
    private String sessionId;

    /** 链路追踪ID */
    private String traceId;

    /** 请求分级：A/B/C */
    private String grade;

    /** 意图编码 */
    private String intentCode;

    /** 意图名称 */
    private String intentName;

    /** 最终回复话术 */
    private String reply;

    /** 回复类型：TEXT/FACT_CARD/HANDOFF_CARD */
    private String replyType;

    /** 降级级别：L0~L5 */
    private String degradeLevel;

    /** 是否命中 FAQ 直答 */
    private Boolean hitFaq;

    /** 命中的 FAQ ID */
    private Long faqId;

    /** 引用/核验的事实摘要 */
    private List<FactItemVO> facts;

    /** 未进入答案的商品/活动（禁提） */
    private List<String> excludedIds;

    /** 禁提话题（如"价格"、"库存"） */
    private List<String> forbiddenTopics;

    /** 免责声明（必附） */
    private String disclaimer;

    /** 各 stage 耗时 */
    private List<StageCostVO> stages;
}
