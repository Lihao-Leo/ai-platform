package ps.lylb.ai.guide.biz.governor;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.model.facts.ExcludedItem;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.retrieve.Candidate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 输出治理（R4 输出侧门禁，零大模型）
 * 规则校验：
 * 1. 数值溯源：回复中每个价格数值必须与 facts 快照一致（数值比对，容差 0.01）
 * 2. forbidden_topics：禁提话题出现即拦截（如价格被禁时回复含"xx元"）
 * 3. excluded 商品：被剔除商品（ID/标题）不得出现
 * 失败重试 1 次（R1 唯一例外，触发率≤5%），再失败降级事实卡片
 */
@Slf4j
@Component
public class OutputGovernor {

    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

    /** 禁提"价格"时的价格表述特征 */
    private static final String PRICE_PATTERN = "([¥￥]\\s*\\d+)|(\\d+(?:\\.\\d+)?\\s*元)";

    /** 禁提"库存"时的库存断言特征 */
    private static final String STOCK_PATTERN = "(有货|有库存|现货|断货|缺货|无货)";

    /** 禁提"活动档期"时的档期断言特征 */
    private static final String ACTIVITY_TIME_PATTERN = "(截止|结束于|活动到)\\s*\\d";

    /** 生成重试开关默认开启（Spring 环境按 guide.governor.retry-enabled 覆盖） */
    @Value("${guide.governor.retry-enabled:true}")
    private boolean retryEnabled = true;

    @javax.annotation.Resource
    private NumericExtractor numericExtractor;

    public boolean isRetryEnabled() {
        return retryEnabled;
    }

    /**
     * 多分支模式的子串检测（matches 会被交替优先级破坏，必须用 find）
     */
    private boolean find(String pattern, String text) {
        return java.util.regex.Pattern.compile(pattern).matcher(text).find();
    }

    @Data
    @AllArgsConstructor
    public static class GovernResult {
        private boolean passed;
        private List<String> violations;
    }

    /**
     * 治理校验
     *
     * @param reply         待治理回复
     * @param factsPackage  facts 包（唯一事实来源）
     * @param allCandidates 本次候选（含被剔除，用于标题级禁提检测）
     */
    public GovernResult check(String reply, FactsPackage factsPackage, List<Candidate> allCandidates) {
        List<String> violations = new ArrayList<>();
        if (reply == null || reply.isEmpty()) {
            violations.add("回复为空");
            return new GovernResult(false, violations);
        }
        List<String> forbiddenTopics = factsPackage.getForbiddenTopics();
        // 1. forbidden_topics 检测（用 find()：模式含多分支，matches 会被交替优先级破坏）
        if (containsTopic(forbiddenTopics, "价格") && find(PRICE_PATTERN, reply)) {
            violations.add("禁提话题[价格]出现在回复中");
        }
        if (containsTopic(forbiddenTopics, "库存") && find(STOCK_PATTERN, reply)) {
            violations.add("禁提话题[库存]出现在回复中");
        }
        if (containsAnyTopic(forbiddenTopics, "活动档期", "活动") && find(ACTIVITY_TIME_PATTERN, reply)) {
            violations.add("禁提话题[活动档期]出现在回复中");
        }
        // 2. excluded 商品禁提（ID 或标题片段）
        for (ExcludedItem excluded : factsPackage.getExcluded()) {
            if (excluded.getSourceId() != null && reply.contains(excluded.getSourceId())) {
                violations.add("被剔除商品出现: " + excluded.getSourceId());
            }
            String excludedTitle = findCandidateSnippet(allCandidates, excluded.getSourceId());
            if (excludedTitle != null && excludedTitle.length() > 2 && reply.contains(excludedTitle)) {
                violations.add("被剔除商品标题出现: " + excludedTitle);
            }
        }
        // 3. 数值溯源：回复中价格数值必须来自 facts 快照
        List<BigDecimal> verifiedPrices = collectVerifiedPrices(factsPackage);
        boolean priceAllowed = !containsTopic(forbiddenTopics, "价格");
        List<BigDecimal> replyPrices = numericExtractor.extractPrices(reply);
        for (BigDecimal price : replyPrices) {
            boolean matched = false;
            for (BigDecimal verified : verifiedPrices) {
                if (verified.subtract(price).abs().compareTo(TOLERANCE) <= 0) {
                    matched = true;
                    break;
                }
            }
            if (!matched && priceAllowed) {
                violations.add("回复价格数值无事实来源: " + price.toPlainString());
            }
        }
        boolean passed = violations.isEmpty();
        if (!passed) {
            log.warn("输出治理拦截: violations={}", violations);
        }
        return new GovernResult(passed, violations);
    }

    private List<BigDecimal> collectVerifiedPrices(FactsPackage factsPackage) {
        List<BigDecimal> prices = new ArrayList<>();
        for (FactItem item : factsPackage.getItems()) {
            String price = item.getFields() == null ? null : item.getFields().get("price");
            if (price != null && !price.isEmpty()) {
                try {
                    prices.add(new BigDecimal(price).stripTrailingZeros());
                } catch (NumberFormatException ignore) {
                    // 非法事实值不作为比对基准
                }
            }
        }
        return prices;
    }

    private String findCandidateSnippet(List<Candidate> candidates, String sourceId) {
        if (candidates == null) {
            return null;
        }
        for (Candidate candidate : candidates) {
            if (candidate.getSourceId().equals(sourceId)) {
                return candidate.getSnippet();
            }
        }
        return null;
    }

    private boolean containsTopic(List<String> topics, String topic) {
        return topics != null && topics.contains(topic);
    }

    private boolean containsAnyTopic(List<String> topics, String... candidates) {
        if (topics == null) {
            return false;
        }
        for (String candidate : candidates) {
            if (topics.contains(candidate)) {
                return true;
            }
        }
        return false;
    }
}
