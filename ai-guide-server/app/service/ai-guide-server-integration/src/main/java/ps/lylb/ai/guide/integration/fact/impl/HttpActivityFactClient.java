package ps.lylb.ai.guide.integration.fact.impl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.FactApiProperties;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.ActivityFactClient;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * 活动事实 HTTP 实现（guide.mock.activity=false 时启用）
 */
@Component
@ConditionalOnProperty(name = "guide.mock.activity", havingValue = "false", matchIfMissing = true)
public class HttpActivityFactClient extends AbstractHttpFactClient implements ActivityFactClient {

    @Resource
    private FactApiProperties factApiProperties;

    @Override
    public Map<String, ActivityFact> batchQuery(List<String> activityIds) {
        return execute(factApiProperties.getActivityBaseUrl(), "/v1/facts/activity/batchQuery",
                activityIds, null, Parsers::activity);
    }
}
