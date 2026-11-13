package ps.lylb.ai.knowledge.integration.dify;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

import java.io.Serializable;

/**
 * Dify segment 响应（chunk 级增量同步用）
 */
@Data
public class DifySegmentResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** segment_id */
    private String id;

    /** 块内容 */
    private String content;

    /** 是否启用 */
    private Boolean enabled;

    /** 状态: completed/queuing/indexing/error */
    private String status;

    /** 词数 */
    @JSONField(name = "word_count")
    private Integer wordCount;
}
