package ps.lylb.ai.guide.integration.fact.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.GuideMockProperties;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.ActivityFactClient;
import ps.lylb.ai.guide.integration.mock.MockFactDataHolder;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 活动事实 Mock 实现
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.activity", havingValue = "true")
public class MockActivityFactClient implements ActivityFactClient {

    @Resource
    private GuideMockProperties mockProperties;

    @Override
    public Map<String, ActivityFact> batchQuery(List<String> activityIds) {
        delay();
        Map<String, ActivityFact> result = new HashMap<>(activityIds.size() * 2);
        for (String activityId : activityIds) {
            ActivityFact fact = MockFactDataHolder.activity(activityId);
            if (fact != null) {
                result.put(activityId, fact);
            }
        }
        return result;
    }

    private void delay() {
        if (mockProperties.getDelayMs() > 0) {
            try {
                Thread.sleep(mockProperties.getDelayMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
