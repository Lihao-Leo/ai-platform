package ps.lylb.ai.guide.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

/**
 * 单个 stage 的 span 数据（Langfuse 富 trace 上报传输结构）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TraceSpanDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 阶段编码：L1/L2/L3/L3.5/L4/GOVERN */
    private String stage;

    /** 耗时(ms) */
    private long costMs;

    /** 阶段开始时间（epoch ms） */
    private long beginTime;

    /** 阶段业务数据（候选数/核验结果等） */
    private Map<String, Object> businessData;
}
