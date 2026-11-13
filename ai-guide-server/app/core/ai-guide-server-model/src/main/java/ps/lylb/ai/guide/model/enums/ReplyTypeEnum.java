package ps.lylb.ai.guide.model.enums;

/**
 * 回复类型枚举
 */
public enum ReplyTypeEnum {

    /** 自然话术（LLM 生成或模板渲染） */
    TEXT("TEXT", "话术"),
    /** 事实卡片（治理失败/核验降级时的事实直出） */
    FACT_CARD("FACT_CARD", "事实卡片"),
    /** 交接卡片（存活=0/全链路降级转人工） */
    HANDOFF_CARD("HANDOFF_CARD", "交接卡片");

    private final String code;
    private final String desc;

    ReplyTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }
}
