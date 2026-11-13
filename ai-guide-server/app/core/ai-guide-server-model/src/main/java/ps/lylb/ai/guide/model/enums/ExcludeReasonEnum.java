package ps.lylb.ai.guide.model.enums;

/**
 * 核验剔除原因枚举
 */
public enum ExcludeReasonEnum {

    OFF_SHELF("OFF_SHELF", "已下架"),
    NOT_IN_STORE("NOT_IN_STORE", "不在本店可售"),
    ACTIVITY_ENDED("ACTIVITY_ENDED", "活动已结束"),
    NOT_FOUND("NOT_FOUND", "查无此商品/活动"),
    VERIFY_TIMEOUT("VERIFY_TIMEOUT", "核验超时");

    private final String code;
    private final String desc;

    ExcludeReasonEnum(String code, String desc) {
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
