package ps.lylb.ai.guide.biz.grade;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;
import ps.lylb.ai.guide.model.enums.GradeEnum;
import ps.lylb.ai.guide.model.enums.RouteMatchTypeEnum;
import ps.lylb.ai.guide.model.grade.GradeResult;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.model.response.RouteRuleVO;

import javax.annotation.Resource;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 请求分级引擎（L1 规则 + L2 意图信号，配置驱动热生效）
 * first-match-wins（priority 降序）：
 * 1. SLOT 规则：点名 SKU → C（导购点名必核验）
 * 2. KEYWORD 规则：动态事实关键词 → C
 * 3. INTENT 规则：意图默认分级
 * 4. 兜底 B
 */
@Slf4j
@Component
public class RequestGrader {

    @Resource
    private RuleCacheManager ruleCacheManager;

    public GradeResult grade(String content, IntentResult intent, SlotResult slots) {
        GradeResult result = new GradeResult();
        List<RouteRuleVO> rules = ruleCacheManager.getRouteRules();
        if (rules != null) {
            for (RouteRuleVO rule : rules) {
                if (rule.getEnabled() == null || rule.getEnabled() != 1) {
                    continue;
                }
                GradeEnum matched = matchRule(rule, content, intent, slots);
                if (matched != null) {
                    result.setGrade(matched.getCode());
                    result.setReason(rule.getMatchType() + ":" + rule.getMatchValue());
                    result.setRuleId(rule.getId());
                    log.debug("分级命中规则: rule={}, grade={}", rule.getRuleName(), matched.getCode());
                    return result;
                }
            }
        }
        // 规则表为空/未命中：意图默认分级兜底
        String fallbackGrade = intent == null ? GradeEnum.B.getCode()
                : fallbackByIntentCode(intent.getIntentCode());
        result.setGrade(fallbackGrade);
        result.setReason("INTENT_DEFAULT");
        return result;
    }

    private GradeEnum matchRule(RouteRuleVO rule, String content, IntentResult intent, SlotResult slots) {
        String matchType = rule.getMatchType() == null ? "" : rule.getMatchType().toUpperCase();
        if (RouteMatchTypeEnum.SLOT.getCode().equals(matchType)) {
            // 槽位规则：点名 SKU 非空即命中
            if (slots != null && slots.getSkuIds() != null && !slots.getSkuIds().isEmpty()) {
                return GradeEnum.of(rule.getTargetGrade());
            }
            return null;
        }
        if (RouteMatchTypeEnum.KEYWORD.getCode().equals(matchType)) {
            try {
                if (content != null && Pattern.compile(rule.getMatchValue()).matcher(content).find()) {
                    return GradeEnum.of(rule.getTargetGrade());
                }
            } catch (Exception e) {
                log.warn("分级规则正则非法: id={}, {}", rule.getId(), e.getMessage());
            }
            return null;
        }
        if (RouteMatchTypeEnum.INTENT.getCode().equals(matchType)) {
            if (intent != null && rule.getMatchValue().equals(intent.getIntentCode())) {
                return GradeEnum.of(rule.getTargetGrade());
            }
            return null;
        }
        return null;
    }

    private String fallbackByIntentCode(String intentCode) {
        // 意图枚举自带默认分级（配置表缺失时的静态兜底）
        ps.lylb.ai.guide.model.enums.IntentEnum intentEnum =
                ps.lylb.ai.guide.model.enums.IntentEnum.of(intentCode);
        return intentEnum == null ? GradeEnum.B.getCode() : intentEnum.getDefaultGrade();
    }
}
