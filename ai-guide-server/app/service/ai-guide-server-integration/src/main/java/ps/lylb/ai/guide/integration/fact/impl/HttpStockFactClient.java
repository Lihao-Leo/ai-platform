package ps.lylb.ai.guide.integration.fact.impl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.FactApiProperties;
import ps.lylb.ai.guide.integration.fact.StockFact;
import ps.lylb.ai.guide.integration.fact.StockFactClient;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * 库存事实 HTTP 实现（guide.mock.stock=false 时启用）
 */
@Component
@ConditionalOnProperty(name = "guide.mock.stock", havingValue = "false", matchIfMissing = true)
public class HttpStockFactClient extends AbstractHttpFactClient implements StockFactClient {

    @Resource
    private FactApiProperties factApiProperties;

    @Override
    public Map<String, StockFact> batchQuery(List<String> skuIds, String storeCode) {
        return execute(factApiProperties.getStockBaseUrl(), "/v1/facts/stock/batchQuery",
                skuIds, storeCode, Parsers::stock);
    }
}
