package ps.lylb.ai.guide.model.enums;

/**
 * 知识主体类型枚举
 */
public enum SourceTypeEnum {

    /** 商品 SKU */
    SKU("SKU", "商品"),
    /** 促销活动 */
    ACTIVITY("ACTIVITY", "活动"),
    /** FAQ */
    FAQ("FAQ", "常见问题");

    private final String code;
    private final String desc;

    SourceTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static SourceTypeEnum of(String code) {
        for (SourceTypeEnum type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }
        return SKU;
    }
}
