package ps.lylb.ai.guide.model.facts;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 被剔除候选（L3.5 剔除明细，注入 Dify 禁提）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExcludedItem implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 剔除主体ID */
    private String sourceId;

    /** 主体类型 */
    private String sourceType;

    /** 剔除原因：OFF_SHELF/NOT_IN_STORE/ACTIVITY_ENDED/NOT_FOUND/VERIFY_TIMEOUT */
    private String reason;

    /** 剔除原因描述（用于事实卡片） */
    private String reasonDesc;
}
