package ps.lylb.ai.knowledge.model.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识块映射 DTO — Service 接口层使用，不暴露 DO
 */
@Data
public class ChunkMappingDTO {

    private Long id;
    private Long mappingId;
    private Long configId;
    private String datasetId;
    private String sourceId;
    private String chunkKey;
    private Integer chunkIndex;
    private String segmentId;
    private String chunkHash;
    private String chunkTitle;
    private String contentText;
    private String metadataJson;
    private String syncStatus;
    private LocalDateTime lastSyncTime;
}
