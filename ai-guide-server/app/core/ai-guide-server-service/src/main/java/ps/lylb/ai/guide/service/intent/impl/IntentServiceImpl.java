package ps.lylb.ai.guide.service.intent.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.integration.config.NlpProperties;
import ps.lylb.ai.guide.integration.nlp.NlpIntentClient;
import ps.lylb.ai.guide.integration.nlp.NlpIntentRequest;
import ps.lylb.ai.guide.integration.nlp.NlpIntentResponse;
import ps.lylb.ai.guide.model.enums.IntentEnum;
import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.response.IntentConfigVO;
import ps.lylb.ai.guide.service.intent.IntentService;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 意图分类服务实现（L2"规则+小模型"）
 * 1. 规则词典 contains 命中（精确优先，词典来自意图配置表）
 * 2. 规则未命中 → NLP 小分类（ai-guide-nlp：embedding 相似度，非 LLM，R1 合规），
 *    类目触发样例随请求下发（词典即样例，配置驱动闭环）；NLP 不可用降级兜底
 * 3. 兜底 CHAT_CHITCHAT。纯规则路径 P95 <10ms；NLP 路径 <60ms 预算
 */
@Slf4j
@Service
public class IntentServiceImpl implements IntentService {

    @Resource
    private NlpProperties nlpProperties;

    @Resource
    private NlpIntentClient nlpIntentClient;

    @Override
    public IntentResult classify(String content, List<IntentConfigVO> intentConfigs) {
        IntentResult result = new IntentResult();
        if (!StringUtils.hasText(content) || intentConfigs == null || intentConfigs.isEmpty()) {
            return fallback(result);
        }
        // ---- 1. 规则词典（精确命中优先）----
        IntentConfigVO best = null;
        String hitKeyword = null;
        // intentConfigs 已按 priority 降序；同级取词典更长（更具体）者优先
        for (IntentConfigVO config : intentConfigs) {
            String hit = matchKeywords(content, config.getKeywords());
            if (hit != null) {
                if (best == null || config.getPriority() > best.getPriority()
                        || (config.getPriority().equals(best.getPriority()) && hit.length() > hitKeyword.length())) {
                    best = config;
                    hitKeyword = hit;
                }
            }
        }
        if (best != null) {
            result.setIntentCode(best.getIntentCode());
            result.setIntentName(best.getIntentName());
            result.setScore(best.getPriority());
            result.setHitBy("KEYWORD");
            result.setFallback(false);
            log.debug("意图规则命中: code={}, hitKeyword={}", best.getIntentCode(), hitKeyword);
            return result;
        }
        // ---- 2. NLP 小分类（规则未命中时的语义泛化，两档：≥high 直接采纳 / low~high 需关键词弱校验）----
        if (nlpProperties.isNlpEnabled()) {
            try {
                NlpIntentResponse nlp = nlpIntentClient.classify(content, toCandidates(intentConfigs));
                double score = nlp.getScore() == null ? 0 : nlp.getScore();
                double high = nlpProperties.getNlpHighThreshold();
                double low = nlpProperties.getNlpThreshold();
                if (nlp.getIntentCode() != null && !Boolean.TRUE.equals(nlp.getFallback())) {
                    boolean strong = score >= high;
                    // 模糊带（low~high）：结合关键词弱校验——top1 类的词典与问题有 2-gram 重叠才采纳
                    boolean weakKeywordHit = false;
                    if (!strong && score >= low) {
                        IntentConfigVO topConfig = findConfig(intentConfigs, nlp.getIntentCode());
                        weakKeywordHit = topConfig != null && weakKeywordOverlap(content, topConfig.getKeywords());
                    }
                    if (strong || (score >= low && weakKeywordHit)) {
                        result.setIntentCode(nlp.getIntentCode());
                        result.setIntentName(intentName(intentConfigs, nlp.getIntentCode()));
                        result.setScore((int) Math.round(score * 100));
                        result.setHitBy(strong ? "NLP" : "NLP_WEAK");
                        result.setFallback(false);
                        log.debug("意图NLP命中: code={}, score={}, strong={}", nlp.getIntentCode(), score, strong);
                        return result;
                    }
                }
            } catch (Exception e) {
                // NLP 不可用：降级兜底（链路不阻断）
                log.info("NLP意图分类不可用，走兜底: {}", e.getMessage());
            }
        }
        return fallback(result);
    }

    /**
     * 意图配置 → NLP 类目（词典分号拆样例句，配置驱动）
     */
    private NlpIntentRequest toCandidates(List<IntentConfigVO> intentConfigs) {
        NlpIntentRequest request = new NlpIntentRequest();
        List<NlpIntentRequest.Candidate> candidates = new ArrayList<>(intentConfigs.size());
        for (IntentConfigVO config : intentConfigs) {
            List<String> seeds = new ArrayList<>();
            if (StringUtils.hasText(config.getKeywords())) {
                for (String keyword : config.getKeywords().split(";")) {
                    if (StringUtils.hasText(keyword)) {
                        seeds.add(keyword.trim());
                    }
                }
            }
            if (seeds.isEmpty() && StringUtils.hasText(config.getIntentName())) {
                seeds.add(config.getIntentName());
            }
            candidates.add(new NlpIntentRequest.Candidate(config.getIntentCode(), config.getIntentName(), seeds));
        }
        request.setCandidates(candidates);
        return request;
    }

    private String intentName(List<IntentConfigVO> intentConfigs, String intentCode) {
        for (IntentConfigVO config : intentConfigs) {
            if (config.getIntentCode().equals(intentCode)) {
                return config.getIntentName();
            }
        }
        return intentCode;
    }

    private String matchKeywords(String content, String keywords) {
        if (!StringUtils.hasText(keywords)) {
            return null;
        }
        for (String keyword : keywords.split(";")) {
            if (StringUtils.hasText(keyword) && content.contains(keyword.trim())) {
                return keyword.trim();
            }
        }
        return null;
    }

    private IntentConfigVO findConfig(List<IntentConfigVO> intentConfigs, String intentCode) {
        for (IntentConfigVO config : intentConfigs) {
            if (config.getIntentCode().equals(intentCode)) {
                return config;
            }
        }
        return null;
    }

    /**
     * 关键词弱校验：词典任一关键词与问题存在连续 2 字重叠（模糊带采纳依据）
     */
    private boolean weakKeywordOverlap(String content, String keywords) {
        if (!StringUtils.hasText(keywords)) {
            return false;
        }
        for (String keyword : keywords.split(";")) {
            String k = keyword.trim();
            if (k.length() < 2) {
                continue;
            }
            for (int i = 0; i + 2 <= k.length(); i++) {
                if (content.contains(k.substring(i, i + 2))) {
                    return true;
                }
            }
        }
        return false;
    }

    private IntentResult fallback(IntentResult result) {
        IntentEnum fallbackIntent = IntentEnum.CHAT_CHITCHAT;
        result.setIntentCode(fallbackIntent.getCode());
        result.setIntentName(fallbackIntent.getName());
        result.setScore(0);
        result.setHitBy("DEFAULT");
        result.setFallback(true);
        return result;
    }
}
