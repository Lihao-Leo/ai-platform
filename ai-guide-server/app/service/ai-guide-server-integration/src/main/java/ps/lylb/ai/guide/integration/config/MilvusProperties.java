package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Milvus 向量召回配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "milvus")
public class MilvusProperties {

    private String host;

    private int port = 19530;

    /** 集合名（SKU+活动混合检索） */
    private String collection = "guide_sku_activity";

    /** 向量维度（与 embedding 模型一致） */
    private int dim = 1024;

    /** HNSW 搜索参数 ef（与建索引 efConstruction 配套；nprobe 是 IVF 参数，对 HNSW 无效） */
    private int searchEf = 64;

    /**
     * 原始搜索参数 JSON 覆盖（如 {"nprobe":32} 用于 IVF_SQ8 量化索引）；
     * 留空 = 按 searchEf 构造 HNSW 参数。必须与集合实际索引类型配套。
     */
    private String searchParams = "";

    /**
     * v2 标量过滤开关：true 时检索表达式附带 store_scope / status 保守过滤并使用分区。
     * 仅在集合按 v2 schema（含 store_scope/status 标量字段）重建后开启；
     * 对 v1 集合开启会因字段不存在导致检索失败。
     */
    private boolean scalarFilterEnabled = false;

    /** 限定检索的分区名（逗号分隔，空=全部分区）；需 scalarFilterEnabled 开启后生效 */
    private String partitionNames = "";
}
