package ps.lylb.ai.knowledge.biz.chunk;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ps.lylb.ai.knowledge.model.dto.ChunkDraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 信息单元分块器（v2.0 方案：一个信息单元 = 一个 chunk）
 * chunk_templates_json: [{"key":"basic","title":"基础信息","template":"商品：{NAME}\n品牌：{BRAND}"}]
 * - 未配置/解析失败 → 回退单块（content_template 整块，key="main"），v1 配置零影响
 * - 模板渲染由调用方注入（复用 KnowledgeSyncBiz.renderTemplate 的 {column} 替换与 enrich 逻辑）
 */
@Slf4j
@Component
public class ChunkSplitter {

    /** 回退块键（v1 整文档路径） */
    public static final String MAIN_CHUNK_KEY = "main";

    /**
     * 按信息单元切块
     *
     * @param chunkTemplatesJson 分块模板 JSON 数组（可空）
     * @param fallbackTemplate   回退模板（content_template）
     * @param renderer           模板渲染回调（{column} 替换 + enrich）
     * @return 块草稿列表；模板全部为空返回空列表（由上层质量门禁处理）
     */
    public List<ChunkDraft> split(String chunkTemplatesJson, String fallbackTemplate, TemplateRenderer renderer) {
        List<TemplateItem> items = parseTemplates(chunkTemplatesJson);
        if (items.isEmpty()) {
            // v1 回退：整文档单块
            if (StringUtils.hasText(fallbackTemplate)) {
                items = Collections.singletonList(
                        new TemplateItem(MAIN_CHUNK_KEY, "主体", fallbackTemplate));
            } else {
                return new ArrayList<>();
            }
        }
        List<ChunkDraft> drafts = new ArrayList<>(items.size());
        int index = 0;
        for (TemplateItem item : items) {
            String text;
            try {
                text = renderer.render(item.template);
            } catch (Exception e) {
                log.warn("分块模板渲染失败(跳过该块): key={}, {}", item.key, e.getMessage());
                continue;
            }
            if (!StringUtils.hasText(text)) {
                // 空块跳过（信息缺失时宁缺毋滥，空字段率门禁在上层按行统计）
                continue;
            }
            drafts.add(new ChunkDraft(item.key, index++, item.title, text));
        }
        return drafts;
    }

    /**
     * 解析分块模板配置；空/异常返回空列表（走回退）
     */
    public List<TemplateItem> parseTemplates(String chunkTemplatesJson) {
        if (!StringUtils.hasText(chunkTemplatesJson)) {
            return Collections.emptyList();
        }
        try {
            List<TemplateItem> items = JSON.parseArray(chunkTemplatesJson, TemplateItem.class);
            if (items == null) {
                return Collections.emptyList();
            }
            // key/title 兜底
            List<TemplateItem> valid = new ArrayList<>(items.size());
            int i = 0;
            for (TemplateItem item : items) {
                if (item == null || !StringUtils.hasText(item.template)) {
                    continue;
                }
                if (!StringUtils.hasText(item.key)) {
                    item.key = "chunk" + (++i);
                }
                if (!StringUtils.hasText(item.title)) {
                    item.title = item.key;
                }
                valid.add(item);
            }
            return valid;
        } catch (Exception e) {
            log.warn("chunk_templates_json 解析失败，回退v1整文档: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 模板渲染回调（{column} 替换由宿主实现，ChunkSplitter 保持纯逻辑可测）
     */
    @FunctionalInterface
    public interface TemplateRenderer {
        String render(String template) throws Exception;
    }

    /** 分块模板项（fastjson 反序列化载体） */
    public static class TemplateItem {
        public String key;
        public String title;
        public String template;

        public TemplateItem() {
        }

        public TemplateItem(String key, String title, String template) {
            this.key = key;
            this.title = title;
            this.template = template;
        }
    }
}
