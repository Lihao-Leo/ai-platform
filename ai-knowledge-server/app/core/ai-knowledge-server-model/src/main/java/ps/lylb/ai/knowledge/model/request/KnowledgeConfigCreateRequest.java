package ps.lylb.ai.knowledge.model.request;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 知识库配置 - 创建请求
 */
@Data
public class KnowledgeConfigCreateRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 知识库名称（Dify dataset name） */
    @NotBlank(message = "知识库名称不能为空")
    @Size(max = 100, message = "知识库名称最长100字符")
    private String datasetName;

    /** 数据源查询SQL */
    @NotBlank(message = "查询SQL不能为空")
    private String querySql;

    /** 来源ID字段名 */
    @NotBlank(message = "来源ID字段名不能为空")
    private String sourceIdField;

    /** 来源标题字段名 */
    private String sourceTitleField;

    /** 内容拼装模板 */
    @NotBlank(message = "内容模板不能为空")
    private String contentTemplate;

    /** 分组字段名（SQL列名），为空则逐条模式 */
    private String groupField;

    /** 组内记录渲染模板（groupField有值时必填） */
    private String groupTemplate;

    /** 聚合文档单文档最大记录数，默认100 */
    private Integer groupMaxRecords;

    /** 分块模式 automatic/custom */
    private String chunkMode;

    /** 分块分隔符（chunk_mode=custom时使用） */
    private String chunkSeparator;

    /** 分块最大token数 */
    private Integer chunkMaxTokens;

    /** 索引方式 high_quality/economy */
    private String indexingTechnique;

    /** 检索模式 keyword_search/semantic_search/full_text_search/hybrid_search */
    private String retrievalMethod;

    /** 是否启用同步 0-禁用 1-启用 */
    private Integer syncEnabled;

    /** 备注 */
    @Size(max = 500, message = "备注最长500字符")
    private String remark;
}
