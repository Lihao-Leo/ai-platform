package ps.lylb.ai.knowledge.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Milvus 向量库发布配置（知识生产线双写目标）
 * 集合 schema 与 ai-guide-nlp/scripts/init_milvus.py v2 一致：
 * id/source_type/store_scope/status/brand_id/category_path/snippet/embedding(IP)
 */
@Data
@Component
@ConfigurationProperties(prefix = "milvus")
public class MilvusProperties {

    /** Milvus 地址 */
    private String uri = "http://127.0.0.1:19530";

    /** 集合名 */
    private String collection = "guide_sku_activity";

    /** SKU 分区名 */
    private String skuPartition = "SKU";

    /** 活动/促销分区名 */
    private String activityPartition = "ACTIVITY";
}
