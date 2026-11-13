package ps.lylb.ai.knowledge.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BaseDO;

/**
 * 知识库同步配置 DO
 * 表: knowledge_config
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_knowledge_config")
public class KnowledgeConfigDO extends BaseDO {

    /** Dify dataset_id */
    @TableField("dataset_id")
    private String datasetId;

    /** 知识库名称（Dify dataset name） */
    @TableField("dataset_name")
    private String datasetName;

    /** 数据源查询SQL */
    @TableField("query_sql")
    private String querySql;

    /** 来源ID字段名 */
    @TableField("source_id_field")
    private String sourceIdField;

    /** 来源标题字段名 */
    @TableField("source_title_field")
    private String sourceTitleField;

    /** 内容拼装模板 */
    @TableField("content_template")
    private String contentTemplate;

    /** 信息单元分块模板JSON数组:[{"key":"basic","title":"基础信息","template":"..."}],为空走v1整文档 */
    @TableField("chunk_templates_json")
    private String chunkTemplatesJson;

    /** KO元数据模板JSON:{"brand":"{COL}","store_scope":"{COL}","status":"{COL}","source_type":"promotion"} */
    @TableField("metadata_template_json")
    private String metadataTemplateJson;

    /** 是否发布到Milvus向量库: 0-否 1-是 */
    @TableField("publish_milvus")
    private Integer publishMilvus;

    /** 上次成功同步行数(质量门禁波动对比基准) */
    @TableField("last_row_count")
    private Integer lastRowCount;

    /** 字段富化配置JSON（编码→名称批量翻译） */
    @TableField("enrich_config")
    private String enrichConfig;

    /** 分组字段名（SQL列名），为空则逐条模式 */
    @TableField("group_field")
    private String groupField;

    /** 组内记录渲染模板 */
    @TableField("group_template")
    private String groupTemplate;

    /** 聚合文档单文档最大记录数 */
    @TableField("group_max_records")
    private Integer groupMaxRecords;

    /** 分块模式 automatic/custom */
    @TableField("chunk_mode")
    private String chunkMode;

    /** 分块分隔符（chunk_mode=custom时使用） */
    @TableField("chunk_separator")
    private String chunkSeparator;

    /** 分块最大token数 */
    @TableField("chunk_max_tokens")
    private Integer chunkMaxTokens;

    /** 索引方式 high_quality/economy */
    @TableField("indexing_technique")
    private String indexingTechnique;

    /** 检索模式 keyword_search/semantic_search/full_text_search/hybrid_search */
    @TableField("retrieval_method")
    private String retrievalMethod;

    /** 是否启用同步 0-禁用 1-启用 */
    @TableField("sync_enabled")
    private Integer syncEnabled;

    /** 备注 */
    @TableField("remark")
    private String remark;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
