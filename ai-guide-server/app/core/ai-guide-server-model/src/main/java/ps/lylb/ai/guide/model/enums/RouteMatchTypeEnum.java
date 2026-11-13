package ps.lylb.ai.guide.model.enums;

/**
 * 分级路由规则匹配类型枚举
 */
public enum RouteMatchTypeEnum {

    /** 按意图编码匹配（value=意图code） */
    INTENT("INTENT", "意图匹配"),
    /** 按槽位条件匹配（value=槽位表达式） */
    SLOT("SLOT", "槽位匹配"),
    /** 按关键词/正则匹配（value=正则表达式） */
    KEYWORD("KEYWORD", "关键词匹配");

    private final String code;
    private final String desc;

    RouteMatchTypeEnum(String code, String desc) {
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
