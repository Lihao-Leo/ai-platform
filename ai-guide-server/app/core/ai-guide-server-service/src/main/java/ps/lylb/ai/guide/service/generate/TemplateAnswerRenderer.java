package ps.lylb.ai.guide.service.generate;

import ps.lylb.ai.guide.model.facts.FactsPackage;

/**
 * 模板话术渲染器（L1 生成降级 / L2 核验降级 / 事实卡片）
 * facts 直接渲染，略生硬但准确 —— 红线：降级只影响说多少，不影响对错
 */
public interface TemplateAnswerRenderer {

    /**
     * L1 生成降级：模板 + answer_ground 直出
     */
    String renderFromTemplate(String template, FactsPackage factsPackage);

    /**
     * 事实卡片：fact_lines + snapshot_time（治理重试仍失败/L2 降级）
     */
    String renderFactCard(String template, FactsPackage factsPackage);

    /**
     * 占位符替换（${answer_ground}/${titles}/${fact_lines}/${snapshot_time}）
     */
    String applyPlaceholders(String template, FactsPackage factsPackage);
}
