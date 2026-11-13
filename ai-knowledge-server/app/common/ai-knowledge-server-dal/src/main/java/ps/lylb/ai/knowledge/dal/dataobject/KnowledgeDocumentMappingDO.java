package ps.lylb.ai.knowledge.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BaseDO;

import java.time.LocalDateTime;

/**
 * 知识库文档映射 DO
 * 表: knowledge_document_mapping
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_knowledge_document_mapping")
public class KnowledgeDocumentMappingDO extends BaseDO {

    /** Dify dataset_id */
    @TableField("dataset_id")
    private String datasetId;

    /** 关联配置ID */
    @TableField("config_id")
    private Long configId;

    /** 来源ID */
    @TableField("source_id")
    private String sourceId;

    /** 来源标题 */
    @TableField("source_title")
    private String sourceTitle;

    /** Dify document_id */
    @TableField("dify_document_id")
    private String difyDocumentId;

    /** 内容MD5哈希 */
    @TableField("content_hash")
    private String contentHash;

    /** 文档内容文本 */
    @TableField("content_text")
    private String contentText;

    /** 同步状态 PENDING/SYNCED/FAILED/DELETED */
    @TableField("sync_status")
    private String syncStatus;

    /** 同步模式 PER_RECORD/AGGREGATED */
    @TableField("sync_mode")
    private String syncMode;

    /** 最近同步时间 */
    @TableField("last_sync_time")
    private LocalDateTime lastSyncTime;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
