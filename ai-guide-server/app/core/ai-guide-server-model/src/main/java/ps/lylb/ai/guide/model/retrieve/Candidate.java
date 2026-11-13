package ps.lylb.ai.guide.model.retrieve;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 检索候选（R2 铁律：检索只产候选）
 * 仅允许 sourceId/score/snippet 与通道元数据 sourceType，
 * 禁止出现 price/stock/status/valid_until 等动态事实字段
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Candidate implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 候选主体ID（SKU ID / 活动 ID） */
    private String sourceId;

    /** 通道元数据（静态枚举，非动态事实，用于核验客户端路由）：SKU/ACTIVITY */
    private String sourceType;

    /** 融合得分（RRF/业务重排后） */
    private Double score;

    /** 命中片段（静态文案摘要，来自索引静态字段，不含动态事实） */
    private String snippet;
}
