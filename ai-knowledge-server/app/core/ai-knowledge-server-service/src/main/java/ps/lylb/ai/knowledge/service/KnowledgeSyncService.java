package ps.lylb.ai.knowledge.service;

import ps.lylb.ai.knowledge.model.dto.ChunkMappingDTO;
import ps.lylb.ai.knowledge.model.dto.DocumentMappingDTO;

import java.util.List;

/**
 * 知识库同步 Service 接口
 */
public interface KnowledgeSyncService {

    /** 查询某配置（指定 dataset）下已同步的映射 */
    List<DocumentMappingDTO> listSyncedByConfigId(Long configId, String datasetId);

    /** 插入或更新文档映射（uk_source 冲突时更新并复活旧行，避免重同步撞唯一键） */
    void upsertMapping(DocumentMappingDTO mapping);

    /**
     * 确保主体映射存在并返回带 id 的 DTO（查询→插入/更新，不依赖 useGeneratedKeys 回填；
     * chunk_mapping.mapping_id 外键依赖此 id）
     */
    DocumentMappingDTO ensureMapping(DocumentMappingDTO mapping);

    /** 更新文档映射 */
    void updateMapping(DocumentMappingDTO mapping);

    /** 更新文档映射（保留调用方给定 syncStatus：MANUAL_EDITED 运营手改保护等） */
    void updateMappingRaw(DocumentMappingDTO mapping);

    /** 检测并删除孤儿文档（指定 dataset），返回被删除的映射明细（供 Biz 联动 Milvus 删除） */
    List<DocumentMappingDTO> detectAndDeleteOrphans(Long configId, String datasetId, List<String> activeSourceIds);

    /** 新增失败明细 */
    void insertFailDetail(Long recordId, String sourceId, String sourceTitle, String failReason);

    /** 按知识库ID删除所有文档映射（软删），返回删除数量 */
    int deleteMappingsByDatasetId(String datasetId);

    /** 查询某文档映射下的全部块（按 chunk_index 保序） */
    List<ChunkMappingDTO> listChunksByMappingId(Long mappingId);

    /** 查询某配置下全部已同步块（Milvus 发布/对账用） */
    List<ChunkMappingDTO> listSyncedChunksByConfigId(Long configId);

    /** 插入块映射 */
    void insertChunk(ChunkMappingDTO chunk);

    /** 更新块映射 */
    void updateChunk(ChunkMappingDTO chunk);

    /** 删除块映射（软删，文档级重建/孤儿清理时调用） */
    void deleteChunksByMappingId(Long mappingId);

    /** 删除单条块映射（软删，chunk 消失时调用） */
    void deleteChunkById(Long id);
}
