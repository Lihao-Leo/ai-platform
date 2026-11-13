package ps.lylb.ai.guide.integration.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * ai-guide-nlp（Python NLP 能力服务）配置
 */
@Data
@Component
@ConfigurationProperties(prefix = "guide.intent")
public class NlpProperties {

    /** 是否启用 NLP 意图小分类（关闭则纯规则词典） */
    private boolean nlpEnabled = false;

    /** ai-guide-nlp 服务地址 */
    private String nlpUrl = "http://127.0.0.1:8000";

    /** NLP 命中分数阈值（低档：0.5~high 之间为模糊带，需结合关键词弱校验） */
    private double nlpThreshold = 0.5;

    /** NLP 高置信阈值（≥此值直接采纳，模糊带下限=本值） */
    private double nlpHighThreshold = 0.7;
}
