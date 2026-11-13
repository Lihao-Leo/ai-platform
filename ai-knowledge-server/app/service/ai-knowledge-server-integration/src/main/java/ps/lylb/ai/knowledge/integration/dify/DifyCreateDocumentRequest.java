package ps.lylb.ai.knowledge.integration.dify;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;
import ps.lylb.ai.knowledge.model.enums.ChunkMode;

import java.io.Serializable;
import java.util.*;

/**
 * Dify 创建文档请求
 */
@Data
public class DifyCreateDocumentRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 文档名称 */
    private String name;

    /** 文档文本内容 */
    private String text;

    /** 处理规则 */
    @JSONField(name = "process_rule")
    private ProcessRule processRule;

    /** 索引方式 */
    @JSONField(name = "indexing_technique")
    private String indexingTechnique;

    @Data
    public static class ProcessRule implements Serializable {
        private static final long serialVersionUID = 1L;

        /** 规则模式 automatic/custom */
        private String mode;

        /** 自定义规则（mode=custom时使用） */
        private Map<String, Object> rules = new HashMap<>();
    }

    /**
     * 构建自动分块请求
     */
    public static DifyCreateDocumentRequest buildAutomatic(String name, String text, String indexingTechnique) {
        DifyCreateDocumentRequest request = new DifyCreateDocumentRequest();
        request.name = name;
        request.text = text;
        request.indexingTechnique = indexingTechnique;
        ProcessRule rule = new ProcessRule();
        rule.mode = ChunkMode.AUTOMATIC;
        request.processRule = rule;
        return request;
    }

    /**
     * 构建自定义分块请求
     */
    public static DifyCreateDocumentRequest buildCustom(String name, String text, String indexingTechnique,
                                                         String separator, Integer maxTokens) {
        DifyCreateDocumentRequest request = new DifyCreateDocumentRequest();
        request.name = name;
        request.text = text;
        request.indexingTechnique = indexingTechnique;
        ProcessRule rule = new ProcessRule();
        rule.mode = ChunkMode.CUSTOM;
        Map<String, Object> rules = new HashMap<>();

        // Dify 要求 pre_processing_rules 必填
        List<Map<String, Object>> preProcessingRules = new ArrayList<>();
        Map<String, Object> removeSpaces = new HashMap<>();
        removeSpaces.put("id", "remove_extra_spaces");
        removeSpaces.put("enabled", true);
        preProcessingRules.add(removeSpaces);
        Map<String, Object> removeUrls = new HashMap<>();
        removeUrls.put("id", "remove_urls_emails");
        removeUrls.put("enabled", false);
        preProcessingRules.add(removeUrls);
        rules.put("pre_processing_rules", preProcessingRules);

        Map<String, Object> segmentation = new HashMap<>();
        segmentation.put("separator", separator);
        segmentation.put("max_tokens", maxTokens);
        rules.put("segmentation", segmentation);
        rule.rules = rules;
        request.processRule = rule;
        return request;
    }
}
