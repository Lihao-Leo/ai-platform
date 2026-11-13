package ps.lylb.ai.knowledge.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 同步失败明细 - VO
 */
@Data
public class SyncFailDetailVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long recordId;
    private String sourceId;
    private String sourceTitle;
    private String failReason;
    private String status;
    private LocalDateTime createTime;
}
