package ps.lylb.ai.guide.model.enums;

/**
 * 意图枚举（12 类起步，配置表可扩展）
 * 默认分级：A=问候/闲聊/门店/售后/投诉；B=推荐/点名咨询/功效用法；C=价格/库存/活动/上下架
 */
public enum IntentEnum {

    GREETING("GREETING", "问候寒暄", "A"),
    CHAT_CHITCHAT("CHAT_CHITCHAT", "闲聊", "A"),
    STORE_CONSULT("STORE_CONSULT", "门店信息咨询", "A"),
    AFTER_SALES("AFTER_SALES", "售后会员咨询", "A"),
    COMPLAINT_TRANSFER("COMPLAINT_TRANSFER", "投诉转人工", "A"),

    PRODUCT_RECOMMEND("PRODUCT_RECOMMEND", "商品推荐", "B"),
    PRODUCT_CONSULT("PRODUCT_CONSULT", "商品咨询", "B"),
    USAGE_CONSULT("USAGE_CONSULT", "功效用法咨询", "B"),

    PRICE_CONSULT("PRICE_CONSULT", "价格咨询", "C"),
    STOCK_CONSULT("STOCK_CONSULT", "库存到货咨询", "C"),
    ACTIVITY_CONSULT("ACTIVITY_CONSULT", "活动优惠咨询", "C"),
    AVAILABILITY_CONSULT("AVAILABILITY_CONSULT", "上下架门店可售咨询", "C");

    private final String code;
    private final String name;
    /** 默认分级（意图路由规则缺省值，可被 route_rule 覆盖） */
    private final String defaultGrade;

    IntentEnum(String code, String name, String defaultGrade) {
        this.code = code;
        this.name = name;
        this.defaultGrade = defaultGrade;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDefaultGrade() {
        return defaultGrade;
    }

    public static IntentEnum of(String code) {
        for (IntentEnum intent : values()) {
            if (intent.code.equals(code)) {
                return intent;
            }
        }
        return null;
    }
}
