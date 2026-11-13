package ps.lylb.ai.knowledge.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BaseDO;

import java.time.LocalDateTime;

/**
 * 知识块级映射 DO（chunk 级增量同步核心）
 * 表: ews_ai_knowledge_chunk_mapping
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_knowledge_chunk_mapping")
public class ChunkMappingDO extends BaseDO {

    /** 关联文档映射ID(ews_ai_knowledge_document_mapping.id) */
    @TableField("mapping_id")
    private Long mappingId;

    /** 同步配置ID */
    @TableField("config_id")
    private Long configId;

    /** Dify dataset_id */
    @TableField("dataset_id")
    private String datasetId;

    /** 来源主体ID(SKU/活动编码) */
    @TableField("source_id")
    private String sourceId;

    /** 块键(信息单元标识:basic/efficacy/promotion) */
    @TableField("chunk_key")
    private String chunkKey;

    /** 块序号(保序) */
    @TableField("chunk_index")
    private Integer chunkIndex;

    /** Dify segment_id */
    @TableField("segment_id")
    private String segmentId;

    /** 块哈希(md5(文本归一化+元数据)) */
    @TableField("chunk_hash")
    private String chunkHash;

    /** 块标题 */
    @TableField("chunk_title")
    private String chunkTitle;

    /** 块文本内容 */
    @TableField("content_text")
    private String contentText;

    /** KO元数据JSON */
    @TableField("metadata_json")
    private String metadataJson;

    /** 同步状态: PENDING/SYNCED/FAILED/DELETED */
    @TableField("sync_status")
    private String syncStatus;

    /** 最近同步时间 */
    @TableField("last_sync_time")
    private LocalDateTime lastSyncTime;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
