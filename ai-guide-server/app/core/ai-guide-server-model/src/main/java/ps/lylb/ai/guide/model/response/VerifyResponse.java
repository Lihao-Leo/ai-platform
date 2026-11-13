package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.ArrayList;

/**
 * 事实核验响应（允许 partial）
 */
@Data
public class VerifyResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 核验结果明细（仅存活项） */
    private List<ps.lylb.ai.guide.model.facts.FactItem> items;

    /** 剔除明细（下架/不在本店/已结束/查无） */
    private List<ps.lylb.ai.guide.model.facts.ExcludedItem> excluded = new ArrayList<>();

    /** 超时/查无的 ID（UNKNOWN，不猜测） */
    private List<String> unknownIds;

    /** 是否部分成功 */
    private Boolean partial;

    /** 核验耗时(ms) */
    private Long costMs;

    /** 核验批次ID */
    private String verifyBatchId;
}
