package ps.lylb.ai.guide.model.constants;

/**
 * 链路 stage 常量（R1 trace 断言数据源：stage=L1/L2/L3 的 span 中 llm.calls 恒为 0）
 */
public final class StageConstants {

    private StageConstants() {}

    public static final String L1_ACCESS = "L1";
    public static final String L2_UNDERSTAND = "L2";
    public static final String L3_RETRIEVE = "L3";
    public static final String L35_VERIFY = "L3.5";
    public static final String L4_GENERATE = "L4";
    public static final String GOVERN = "GOVERN";
    public static final String AUDIT = "AUDIT";
}
