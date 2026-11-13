package ps.lylb.ai.knowledge.integration.es;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ES 知识发布配置（关键词检索通道，与 Milvus 语义通道双写）
 */
@Data
@Component
@ConfigurationProperties(prefix = "es")
public class EsProperties {

    /** 是否启用 ES 发布（es.enabled=true 时装配） */
    private boolean enabled = false;

    private List<String> addresses;

    /** 索引前缀：guide_sku / guide_activity */
    private String indexPrefix = "guide_";
}
