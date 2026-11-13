package ps.lylb.ai.guide.model.facts;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

/**
 * 事实条目（R4：每个事实带快照时刻，可溯源）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FactItem implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 事实主体ID */
    private String sourceId;

    /** 主体类型：SKU/ACTIVITY */
    private String sourceType;

    /** 核验字段值（field→value），仅包含回源成功且在核验窗口内的字段 */
    private Map<String, String> fields;

    /** 核验状态：OK/PARTIAL/UNKNOWN */
    private String status;

    /** 快照时刻（毫秒时间戳），取字段中最旧的一次回源时刻 */
    private Long snapshotAt;
}
