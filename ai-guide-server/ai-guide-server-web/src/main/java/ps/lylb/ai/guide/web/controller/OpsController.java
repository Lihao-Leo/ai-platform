package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.biz.config.RuleCacheManager;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;

/**
 * 运维操作接口（规则热生效/敏感词重载）
 */
@Slf4j
@RestController
@RequestMapping("/ops")
public class OpsController {

    @Resource
    private RuleCacheManager ruleCacheManager;

    /**
     * 手动刷新规则缓存（意图/分级规则/降级模板/敏感词热生效）
     */
    @PostMapping("/rule/refresh")
    public Result<Map<String, Object>> refreshRules() {
        ruleCacheManager.refresh();
        Map<String, Object> data = new HashMap<>();
        data.put("lastRefreshTime", ruleCacheManager.getLastRefreshTime());
        data.put("intentCount", ruleCacheManager.getIntentConfigs().size());
        data.put("ruleCount", ruleCacheManager.getRouteRules().size());
        data.put("templateCount", ruleCacheManager.getDegradeTemplates().size());
        data.put("sensitiveWordCount", ruleCacheManager.getSensitiveWords().size());
        return Result.success(data);
    }
}
