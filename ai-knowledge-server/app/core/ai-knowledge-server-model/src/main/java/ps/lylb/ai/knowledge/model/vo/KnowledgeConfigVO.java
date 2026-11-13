package ps.lylb.ai.knowledge.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 知识库配置 - VO
 */
@Data
public class KnowledgeConfigVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String datasetId;
    private String datasetName;
    private String querySql;
    private String sourceIdField;
    private String sourceTitleField;
    private String contentTemplate;

    /** 信息单元分块模板JSON数组,为空走v1整文档 */
    private String chunkTemplatesJson;

    /** KO元数据模板JSON */
    private String metadataTemplateJson;

    /** 是否发布到Milvus向量库: 0-否 1-是 */
    private Integer publishMilvus;

    /** 上次成功同步行数(质量门禁基准) */
    private Integer lastRowCount;

    /** 字段富化配置JSON */
    private String enrichConfig;
    private String groupField;
    private String groupTemplate;
    private Integer groupMaxRecords;
    private String chunkMode;
    private String chunkSeparator;
    private Integer chunkMaxTokens;
    private String indexingTechnique;
    private String retrievalMethod;
    private Integer syncEnabled;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
