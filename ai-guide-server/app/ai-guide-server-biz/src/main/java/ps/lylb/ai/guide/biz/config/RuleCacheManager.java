package ps.lylb.ai.guide.biz.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.model.response.DegradeTemplateVO;
import ps.lylb.ai.guide.model.response.IntentConfigVO;
import ps.lylb.ai.guide.model.response.RouteRuleVO;
import ps.lylb.ai.guide.model.response.SensitiveWordVO;
import ps.lylb.ai.guide.service.configcrud.DegradeTemplateService;
import ps.lylb.ai.guide.service.configcrud.IntentConfigService;
import ps.lylb.ai.guide.service.configcrud.RouteRuleService;
import ps.lylb.ai.guide.service.sensitive.SensitiveWordService;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 规则配置热缓存（变更分级 L1 承载）
 * 意图类目/分级规则/降级模板/敏感词全量加载进内存，定时 30s 刷新；
 * 刷新失败保留旧版本（配置变更走配置中心灰度 + 一键回滚的数据基础）。
 */
@Slf4j
@Component
public class RuleCacheManager {

    @Resource
    private IntentConfigService intentConfigService;

    @Resource
    private RouteRuleService routeRuleService;

    @Resource
    private DegradeTemplateService degradeTemplateService;

    @Resource
    private SensitiveWordService sensitiveWordService;

    /** 启用意图配置（priority 降序） */
    private volatile List<IntentConfigVO> intentConfigs = Collections.emptyList();

    /** 启用分级规则（priority 降序，first-match-wins） */
    private volatile List<RouteRuleVO> routeRules = Collections.emptyList();

    /** 降级模板：scene → content */
    private volatile Map<String, String> degradeTemplates = Collections.emptyMap();

    /** 启用敏感词（L1 敏感词过滤词表，DB 配置驱动） */
    private volatile List<String> sensitiveWords = Collections.emptyList();

    /** 缓载入时间 */
    private volatile long lastRefreshTime = 0L;

    @PostConstruct
    public void init() {
        refresh();
    }

    /**
     * 定时刷新（默认30s，guide.rule-cache.refresh-ms 可调）
     */
    @Scheduled(fixedDelayString = "${guide.rule-cache.refresh-ms:30000}",
            initialDelayString = "${guide.rule-cache.refresh-ms:30000}")
    public void scheduledRefresh() {
        refresh();
    }

    /**
     * 手动刷新（POST /ops/rule/refresh 热生效入口）
     */
    public synchronized void refresh() {
        try {
            List<IntentConfigVO> newIntents = intentConfigService.listEnabled();
            List<RouteRuleVO> newRules = routeRuleService.listEnabled();
            List<DegradeTemplateVO> newTemplates = degradeTemplateService.listEnabled();
            List<String> newWords = new ArrayList<>();
            for (SensitiveWordVO word : sensitiveWordService.listEnabled()) {
                newWords.add(word.getWord());
            }
            Map<String, String> templateMap = new HashMap<>(newTemplates.size() * 2);
            for (DegradeTemplateVO template : newTemplates) {
                templateMap.put(template.getScene(), template.getContent());
            }
            this.intentConfigs = Collections.unmodifiableList(newIntents);
            this.routeRules = Collections.unmodifiableList(newRules);
            this.degradeTemplates = Collections.unmodifiableMap(templateMap);
            this.sensitiveWords = Collections.unmodifiableList(newWords);
            this.lastRefreshTime = System.currentTimeMillis();
            log.info("规则缓存刷新完成: intents={}, rules={}, templates={}, sensitiveWords={}",
                    newIntents.size(), newRules.size(), templateMap.size(), newWords.size());
        } catch (Exception e) {
            // 刷新失败保留旧版本，规则不可用时不阻断链路
            log.warn("规则缓存刷新失败，保留旧版本(规则数={}): {}",
                    routeRules.size(), e.getMessage());
        }
    }

    public List<IntentConfigVO> getIntentConfigs() {
        return intentConfigs;
    }

    public List<RouteRuleVO> getRouteRules() {
        return routeRules;
    }

    public Map<String, String> getDegradeTemplates() {
        return degradeTemplates;
    }

    public List<String> getSensitiveWords() {
        return sensitiveWords;
    }

    /**
     * 按场景取降级模板内容
     */
    public String getTemplate(String scene) {
        return degradeTemplates.get(scene);
    }

    public long getLastRefreshTime() {
        return lastRefreshTime;
    }
}
