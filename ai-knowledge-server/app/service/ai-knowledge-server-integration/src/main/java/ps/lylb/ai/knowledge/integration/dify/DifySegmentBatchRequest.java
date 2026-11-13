package ps.lylb.ai.knowledge.integration.dify;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Dify 批量创建 segment 请求：POST /v1/datasets/{id}/documents/{docId}/segments
 */
@Data
public class DifySegmentBatchRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<SegmentItem> segments = new ArrayList<>();

    @Data
    public static class SegmentItem implements Serializable {
        private static final long serialVersionUID = 1L;

        private String content;

        public SegmentItem() {
        }

        public SegmentItem(String content) {
            this.content = content;
        }
    }
}
