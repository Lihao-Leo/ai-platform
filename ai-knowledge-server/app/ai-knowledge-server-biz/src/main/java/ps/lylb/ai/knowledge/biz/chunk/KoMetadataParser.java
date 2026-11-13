package ps.lylb.ai.knowledge.biz.chunk;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ps.lylb.ai.knowledge.model.dto.KoMetadata;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * KO 元数据解析器
 * metadata_template_json: {"brand":"{BRAND_NAME}","store_scope":"{STORE_CODES}","status":"{STATUS_DESC}","source_type":"promotion"}
 * - 值为模板串（同一 {column} 语法），渲染回调注入
 * - status 枚举白名单外仅告警不阻断（方案门禁：枚举校验 → 告警）
 * - store_scope 空值兜底 "*"（全门店），保守口径：过滤字段宁缺勿错
 */
@Slf4j
@Component
public class KoMetadataParser {

    /** status 枚举白名单（外值告警不阻断） */
    private static final Set<String> STATUS_WHITELIST = new HashSet<>(Arrays.asList(
            "ON_SALE", "OFF_SALE", "ONGOING", "UPCOMING", "ENDED",
            "在售", "停售", "下架", "进行中", "未开始", "已结束", "已暂停"));

    /**
     * 解析并渲染 KO 元数据
     *
     * @param metadataTemplateJson 元数据模板 JSON（可空）
     * @param renderer             模板渲染回调
     * @return 元数据对象；模板为空返回 null（无元数据）
     */
    public KoMetadata parse(String metadataTemplateJson, TemplateRenderer renderer) {
        if (!StringUtils.hasText(metadataTemplateJson)) {
            return null;
        }
        KoMetadata metadata = new KoMetadata();
        try {
            com.alibaba.fastjson.JSONObject obj = JSON.parseObject(metadataTemplateJson);
            if (obj == null || obj.isEmpty()) {
                return null;
            }
            metadata.setBrand(renderField(obj, "brand", renderer));
            metadata.setBrandName(renderField(obj, "brand_name", renderer));
            metadata.setCategory(renderField(obj, "category", renderer));
            metadata.setStoreScope(renderField(obj, "store_scope", renderer));
            metadata.setEffectiveWindow(renderField(obj, "effective_window", renderer));
            metadata.setStatus(renderField(obj, "status", renderer));
            metadata.setAudienceTags(renderField(obj, "audience_tags", renderer));
            metadata.setSourceType(renderField(obj, "source_type", renderer));
        } catch (Exception e) {
            log.warn("metadata_template_json 渲染失败，本行无元数据: {}", e.getMessage());
            return null;
        }
        // status 白名单校验（告警不阻断）
        if (StringUtils.hasText(metadata.getStatus()) && !STATUS_WHITELIST.contains(metadata.getStatus().trim())) {
            log.warn("KO元数据status非白名单值(告警不阻断): {}", metadata.getStatus());
        }
        // store_scope 空值兜底 "*"
        if (!StringUtils.hasText(metadata.getStoreScope())) {
            metadata.setStoreScope("*");
        }
        return metadata;
    }

    /**
     * 序列化为 metadata_json（chunk_hash 与落库用）
     */
    public String toJson(KoMetadata metadata) {
        if (metadata == null) {
            return null;
        }
        return JSON.toJSONString(metadata);
    }

    private String renderField(com.alibaba.fastjson.JSONObject obj, String field, TemplateRenderer renderer) {
        String template = obj.getString(field);
        if (!StringUtils.hasText(template)) {
            return "";
        }
        try {
            String value = renderer.render(template);
            return value == null ? "" : value.trim();
        } catch (Exception e) {
            log.warn("KO元数据字段渲染失败: field={}, {}", field, e.getMessage());
            return "";
        }
    }

    /**
     * 模板渲染回调
     */
    @FunctionalInterface
    public interface TemplateRenderer {
        String render(String template) throws Exception;
    }
}
