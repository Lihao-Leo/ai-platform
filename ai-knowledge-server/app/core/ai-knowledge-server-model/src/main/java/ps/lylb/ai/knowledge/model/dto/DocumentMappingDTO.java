package ps.lylb.ai.knowledge.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文档映射 DTO — Service 接口层使用，不暴露 DO
 */
@Data
public class DocumentMappingDTO {

    private Long id;
    private String datasetId;
    private Long configId;
    private String sourceId;
    private String sourceTitle;
    private String difyDocumentId;
    private String contentHash;
    private String contentText;
    private String syncStatus;
    private String syncMode;
    private LocalDateTime lastSyncTime;
}
