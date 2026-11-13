package ps.lylb.ai.knowledge.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.knowledge.dal.dataobject.KnowledgeDocumentMappingDO;

import java.util.List;

@Mapper
public interface KnowledgeDocumentMappingMapper extends BaseMapper<KnowledgeDocumentMappingDO> {

    /**
     * 查询某配置（指定 dataset）下已同步的映射。按 dataset 限定，避免 config 换 dataset 后旧映射干扰 skip。
     */
    List<KnowledgeDocumentMappingDO> selectSyncedByConfigId(@Param("configId") Long configId,
                                                             @Param("datasetId") String datasetId);

    /**
     * 查询某配置（指定 dataset）下的孤儿文档（sourceId不在给定的ID列表中）
     */
    List<KnowledgeDocumentMappingDO> selectOrphanedByConfigId(@Param("configId") Long configId,
                                                               @Param("datasetId") String datasetId,
                                                               @Param("activeSourceIds") List<String> activeSourceIds);

    /**
     * 物理删除某知识库的所有映射（绕过 @TableLogic；重置/重建场景用，避免软删残留占用 uk_source 唯一键）
     */
    @Delete("DELETE FROM ews_ai_knowledge_document_mapping WHERE dataset_id = #{datasetId}")
    int hardDeleteByDatasetId(@Param("datasetId") String datasetId);

    /**
     * 插入或按 uk_source 冲突时更新：彻底解决"软删/非SYNCED旧行占用唯一键导致重同步 INSERT 失败"。
     * 冲突时把旧行复活（is_deleted=0）并刷新全部字段。
     * id = LAST_INSERT_ID(id) + useGeneratedKeys：保证 upsert 后回填行 id（chunk_mapping.mapping_id 关联依赖）。
     */
    @Insert("INSERT INTO ews_ai_knowledge_document_mapping " +
            "(dataset_id, config_id, source_id, source_title, dify_document_id, content_hash, content_text, sync_status, sync_mode, last_sync_time, is_deleted) " +
            "VALUES (#{datasetId}, #{configId}, #{sourceId}, #{sourceTitle}, #{difyDocumentId}, #{contentHash}, #{contentText}, #{syncStatus}, #{syncMode}, #{lastSyncTime}, 0) " +
            "ON DUPLICATE KEY UPDATE " +
            "id = LAST_INSERT_ID(id), " +
            "source_title = VALUES(source_title), dify_document_id = VALUES(dify_document_id), " +
            "content_hash = VALUES(content_hash), content_text = VALUES(content_text), " +
            "sync_status = VALUES(sync_status), sync_mode = VALUES(sync_mode), " +
            "last_sync_time = VALUES(last_sync_time), is_deleted = 0")
    @org.apache.ibatis.annotations.Options(useGeneratedKeys = true, keyProperty = "id")
    int upsert(KnowledgeDocumentMappingDO mappingDO);
}
