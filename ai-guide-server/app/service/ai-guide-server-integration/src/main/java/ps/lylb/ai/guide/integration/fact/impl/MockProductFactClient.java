package ps.lylb.ai.guide.integration.fact.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.GuideMockProperties;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.ProductFactClient;
import ps.lylb.ai.guide.integration.mock.MockFactDataHolder;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品事实 Mock 实现
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.product", havingValue = "true")
public class MockProductFactClient implements ProductFactClient {

    @Resource
    private GuideMockProperties mockProperties;

    @Override
    public Map<String, ProductFact> batchQuery(List<String> skuIds) {
        delay();
        Map<String, ProductFact> result = new HashMap<>(skuIds.size() * 2);
        for (String skuId : skuIds) {
            ProductFact fact = MockFactDataHolder.product(skuId);
            if (fact != null) {
                result.put(skuId, fact);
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
