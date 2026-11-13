package ps.lylb.ai.guide.service.generate.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.service.generate.TemplateAnswerRenderer;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 模板话术渲染器实现
 * facts 是唯一渲染来源，不做任何语义生成；缺字段整行省略
 */
@Slf4j
@Service
public class TemplateAnswerRendererImpl implements TemplateAnswerRenderer {

    @Override
    public String renderFromTemplate(String template, FactsPackage factsPackage) {
        if (!StringUtils.hasText(template)) {
            return renderFactCard("为您找到：\n${fact_lines}\n以上信息核实于 ${snapshot_time}", factsPackage);
        }
        return applyPlaceholders(template, factsPackage);
    }

    @Override
    public String renderFactCard(String template, FactsPackage factsPackage) {
        if (!StringUtils.hasText(template)) {
            template = "为您查到：\n${fact_lines}\n以上信息核实于 ${snapshot_time}";
        }
        return applyPlaceholders(template, factsPackage);
    }

    @Override
    public String applyPlaceholders(String template, FactsPackage factsPackage) {
        if (template == null) {
            return "";
        }
        String result = template;
        result = result.replace("${answer_ground}", factsPackage.getAnswerGround() == null
                ? "" : factsPackage.getAnswerGround().trim());
        result = result.replace("${titles}", renderTitles(factsPackage));
        result = result.replace("${fact_lines}", renderFactLines(factsPackage));
        result = result.replace("${snapshot_time}", renderSnapshotTime(factsPackage));
        return result;
    }

    private String renderTitles(FactsPackage factsPackage) {
        StringBuilder sb = new StringBuilder();
        for (FactItem item : factsPackage.getItems()) {
            String title = item.getFields() == null ? null : item.getFields().get("title");
            if (StringUtils.hasText(title)) {
                if (sb.length() > 0) {
                    sb.append("、");
                }
                sb.append(title);
            }
        }
        return sb.toString();
    }

    private String renderFactLines(FactsPackage factsPackage) {
        StringBuilder sb = new StringBuilder();
        for (FactItem item : factsPackage.getItems()) {
            Map<String, String> fields = item.getFields() == null ? new LinkedHashMap<>() : item.getFields();
            if (fields.isEmpty()) {
                continue;
            }
            if ("ACTIVITY".equals(item.getSourceType())) {
                sb.append("· ").append(fields.getOrDefault("title", item.getSourceId()));
                if (StringUtils.hasText(fields.get("activity_desc"))) {
                    sb.append("：").append(fields.get("activity_desc"));
                }
                if (StringUtils.hasText(fields.get("activity_end"))) {
                    sb.append("（截止").append(fields.get("activity_end")).append("）");
                }
            } else {
                sb.append("· ").append(fields.getOrDefault("title", item.getSourceId()));
                if (StringUtils.hasText(fields.get("brand"))) {
                    sb.append("（").append(fields.get("brand")).append("）");
                }
                if (StringUtils.hasText(fields.get("price"))) {
                    sb.append("：").append(fields.get("price")).append("元");
                }
                String quantity = fields.get("stock_quantity");
                if (StringUtils.hasText(quantity)) {
                    sb.append("，".concat("0".equals(quantity) ? "需调货" : "有货"));
                }
            }
            sb.append("\n");
        }
        if (sb.length() == 0) {
            sb.append("暂无可确认的信息");
        }
        return sb.toString();
    }

    private String renderSnapshotTime(FactsPackage factsPackage) {
        long oldest = Long.MAX_VALUE;
        for (FactItem item : factsPackage.getItems()) {
            if (item.getSnapshotAt() != null && item.getSnapshotAt() > 0) {
                oldest = Math.min(oldest, item.getSnapshotAt());
            }
        }
        if (oldest == Long.MAX_VALUE) {
            oldest = System.currentTimeMillis();
        }
        return new SimpleDateFormat("HH:mm").format(new Date(oldest));
    }
}
