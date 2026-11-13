package ps.lylb.ai.guide.model.enums;

/**
 * 降级/兜底模板场景枚举
 */
public enum TemplateSceneEnum {

    /** L1 生成降级：facts 直接渲染的模板话术 */
    L1_GENERATE("L1_GENERATE", "生成降级模板"),
    /** L2 核验降级：少说话术 */
    L2_VERIFY("L2_VERIFY", "核验降级模板"),
    /** L3 核验熔断：转交接话术 */
    L3_BREAKER("L3_BREAKER", "核验熔断模板"),
    /** L4 检索降级：FAQ 兜底话术 */
    L4_RETRIEVE("L4_RETRIEVE", "检索降级模板"),
    /** 事实卡片模板 */
    FACT_CARD("FACT_CARD", "事实卡片模板"),
    /** 人工交接卡片模板 */
    HANDOFF("HANDOFF", "交接卡片模板"),
    /** 免责声明（必附，锁定段） */
    DISCLAIMER("DISCLAIMER", "免责声明"),
    /** 敏感词拒答话术 */
    SENSITIVE_REFUSE("SENSITIVE_REFUSE", "敏感拒答模板");

    private final String code;
    private final String desc;

    TemplateSceneEnum(String code, String desc) {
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
