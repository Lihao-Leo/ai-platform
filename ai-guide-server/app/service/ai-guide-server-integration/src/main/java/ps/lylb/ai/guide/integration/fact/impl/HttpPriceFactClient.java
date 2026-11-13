package ps.lylb.ai.guide.integration.fact.impl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.FactApiProperties;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.PriceFactClient;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * 价格事实 HTTP 实现（guide.mock.price=false 时启用）
 */
@Component
@ConditionalOnProperty(name = "guide.mock.price", havingValue = "false", matchIfMissing = true)
public class HttpPriceFactClient extends AbstractHttpFactClient implements PriceFactClient {

    @Resource
    private FactApiProperties factApiProperties;

    @Override
    public Map<String, PriceFact> batchQuery(List<String> skuIds) {
        return execute(factApiProperties.getPriceBaseUrl(), "/v1/facts/price/batchQuery",
                skuIds, null, Parsers::price);
    }
}
