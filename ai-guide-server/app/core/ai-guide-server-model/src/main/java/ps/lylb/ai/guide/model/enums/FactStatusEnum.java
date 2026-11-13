package ps.lylb.ai.guide.model.enums;

/**
 * 事实核验状态枚举（R4）
 * 宁可少说不可错说：UNKNOWN 不猜测
 */
public enum FactStatusEnum {

    /** 全部字段核验成功 */
    OK("OK", "核验成功"),
    /** 部分字段缺失（partial） */
    PARTIAL("PARTIAL", "部分缺失"),
    /** 超时/查无：不猜测，禁止作为事实输出 */
    UNKNOWN("UNKNOWN", "未知");

    private final String code;
    private final String desc;

    FactStatusEnum(String code, String desc) {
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
