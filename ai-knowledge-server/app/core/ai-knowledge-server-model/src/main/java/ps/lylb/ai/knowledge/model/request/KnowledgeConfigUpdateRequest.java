package ps.lylb.ai.knowledge.model.request;

import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 知识库配置 - 更新请求
 */
@Data
public class KnowledgeConfigUpdateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键（必传） */
    @NotNull(message = "ID不能为空")
    private Long id;

    /** 知识库名称 */
    @Size(max = 100, message = "知识库名称最长100字符")
    private String datasetName;

    /** 数据源查询SQL */
    private String querySql;

    /** 来源ID字段名 */
    private String sourceIdField;

    /** 来源标题字段名 */
    private String sourceTitleField;

    /** 内容拼装模板 */
    private String contentTemplate;

    /** 信息单元分块模板JSON数组,为空走v1整文档 */
    private String chunkTemplatesJson;

    /** KO元数据模板JSON */
    private String metadataTemplateJson;

    /** 是否发布到Milvus向量库: 0-否 1-是 */
    private Integer publishMilvus;

    /** 分组字段名（SQL列名），为空则逐条模式 */
    private String groupField;

    /** 组内记录渲染模板（groupField有值时必填） */
    private String groupTemplate;

    /** 聚合文档单文档最大记录数，默认100 */
    private Integer groupMaxRecords;

    /** 分块模式 automatic/custom */
    private String chunkMode;

    /** 分块分隔符 */
    private String chunkSeparator;

    /** 分块最大token数 */
    private Integer chunkMaxTokens;

    /** 索引方式 */
    private String indexingTechnique;

    /** 检索模式 keyword_search/semantic_search/full_text_search/hybrid_search */
    private String retrievalMethod;

    /** 是否启用同步 0-禁用 1-启用 */
    private Integer syncEnabled;

    /** 备注 */
    @Size(max = 500, message = "备注最长500字符")
    private String remark;
}
