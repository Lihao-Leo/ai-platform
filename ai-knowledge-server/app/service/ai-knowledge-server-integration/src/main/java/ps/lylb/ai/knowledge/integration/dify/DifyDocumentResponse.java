package ps.lylb.ai.knowledge.integration.dify;

import lombok.Data;

import java.io.Serializable;

/**
 * Dify Document 响应
 */
@Data
public class DifyDocumentResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private DocumentInfo document;

    @Data
    public static class DocumentInfo implements Serializable {
        private static final long serialVersionUID = 1L;

        private String id;
        private String name;
        private String status;
    }
}
