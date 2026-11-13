package ps.lylb.ai.knowledge.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 同步记录 - VO
 */
@Data
public class SyncRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private LocalDate syncDate;
    private String datasetId;
    private String datasetName;
    private String status;
    private Integer totalCount;
    private Integer insertCount;
    private Integer updateCount;
    private Integer skipCount;
    private Integer deleteCount;
    private Integer failCount;
    private Integer chunkInsertCount;
    private Integer chunkUpdateCount;
    private Integer chunkDeleteCount;
    private Long costMs;
    private String remark;
    private LocalDateTime createTime;
}
