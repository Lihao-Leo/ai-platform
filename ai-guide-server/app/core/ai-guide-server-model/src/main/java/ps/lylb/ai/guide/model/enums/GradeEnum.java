package ps.lylb.ai.guide.model.enums;

/**
 * 请求分级枚举（R1 流量漏斗）
 * A 直接答：FAQ/模板直出，不走 LLM
 * B 需检索：L3 候选 → L4 生成
 * C 需核验：L3 → L3.5 → L4 → 输出治理全链路
 */
public enum GradeEnum {

    /** A 直接答 */
    A("A", "直接答"),
    /** B 需检索 */
    B("B", "需检索"),
    /** C 需核验 */
    C("C", "需核验");

    private final String code;
    private final String desc;

    GradeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static GradeEnum of(String code) {
        for (GradeEnum grade : values()) {
            if (grade.code.equalsIgnoreCase(code)) {
                return grade;
            }
        }
        return B;
    }
}
