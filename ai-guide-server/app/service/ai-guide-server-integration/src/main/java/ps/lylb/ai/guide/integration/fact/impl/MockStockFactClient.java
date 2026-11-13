package ps.lylb.ai.guide.integration.fact.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.GuideMockProperties;
import ps.lylb.ai.guide.integration.fact.StockFact;
import ps.lylb.ai.guide.integration.fact.StockFactClient;
import ps.lylb.ai.guide.integration.mock.MockFactDataHolder;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 库存事实 Mock 实现
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.stock", havingValue = "true")
public class MockStockFactClient implements StockFactClient {

    @Resource
    private GuideMockProperties mockProperties;

    @Override
    public Map<String, StockFact> batchQuery(List<String> skuIds, String storeCode) {
        delay();
        Map<String, StockFact> result = new HashMap<>(skuIds.size() * 2);
        for (String skuId : skuIds) {
            StockFact fact = MockFactDataHolder.stock(skuId, storeCode);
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
