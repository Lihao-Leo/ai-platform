package ps.lylb.ai.knowledge.integration.dify;

import lombok.Data;

import java.io.Serializable;

/**
 * Dify 更新 segment 请求：PUT /v1/datasets/{id}/documents/{docId}/segments/{segment_id}
 */
@Data
public class DifySegmentUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String content;
}
