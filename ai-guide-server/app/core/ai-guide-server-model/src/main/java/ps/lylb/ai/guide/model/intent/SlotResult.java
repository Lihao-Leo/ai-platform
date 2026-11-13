package ps.lylb.ai.guide.model.intent;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 槽位抽取结果（L2，规则+词典，零 LLM）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SlotResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 品类（如"面霜"） */
    private String category;

    /** 功效（如"控油"、"保湿"） */
    private String efficacy;

    /** 适用人群（如"敏感肌"、"孕妇"） */
    private String audience;

    /** 价格带下限（元） */
    private java.math.BigDecimal priceMin;

    /** 价格带上限（元） */
    private java.math.BigDecimal priceMax;

    /** 抽取到的点名/实体 SKU ID */
    private List<String> skuIds = new ArrayList<>();

    /** 品牌名 */
    private String brand;

    public boolean isEmpty() {
        return category == null && efficacy == null && audience == null
                && priceMin == null && priceMax == null
                && (skuIds == null || skuIds.isEmpty()) && brand == null;
    }
}
