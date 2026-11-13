package ps.lylb.ai.guide.model.enums;

/**
 * 降级阶梯枚举（L0~L5）
 * 红线：降级只影响"说得少不少"，永不影响"说得对不对"
 */
public enum DegradeLevelEnum {

    /** 正常：完整链路，自然话术 */
    L0_NORMAL("L0", "正常"),
    /** 生成降级：Dify 超时/异常 → 模板话术（facts 直接渲染），略生硬但准确 */
    L1_GENERATE_FALLBACK("L1", "生成降级"),
    /** 核验降级：核验部分失败/治理重试仍失败 → 少说：禁谈价格库存，答案变短 */
    L2_VERIFY_DEGRADE("L2", "核验降级"),
    /** 核验熔断：下游不可用/存活=0 → C 类转交接，B 类不受影响 */
    L3_VERIFY_BREAKER("L3", "核验熔断"),
    /** 检索降级：ES/Milvus 异常 → FAQ 缓存兜底，只答高频问题 */
    L4_RETRIEVE_FALLBACK("L4", "检索降级"),
    /** 全链路降级：平台故障 → 全部转人工 */
    L5_MANUAL("L5", "全链路降级");

    private final String code;
    private final String desc;

    DegradeLevelEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 阶梯只升不降：level 数值越大降级越深
     */
    public static DegradeLevelEnum max(DegradeLevelEnum a, DegradeLevelEnum b) {
        if (a == null) {
            return b;
        }
        if (b == null) {
            return a;
        }
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
