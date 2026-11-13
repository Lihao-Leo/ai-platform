package ps.lylb.ai.guide.integration.fact.impl;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.FactApiProperties;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.ProductFactClient;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * 商品事实 HTTP 实现（guide.mock.product=false 时启用）
 */
@Component
@ConditionalOnProperty(name = "guide.mock.product", havingValue = "false", matchIfMissing = true)
public class HttpProductFactClient extends AbstractHttpFactClient implements ProductFactClient {

    @Resource
    private FactApiProperties factApiProperties;

    @Override
    public Map<String, ProductFact> batchQuery(List<String> skuIds) {
        return execute(factApiProperties.getProductBaseUrl(), "/v1/facts/product/batchQuery",
                skuIds, null, Parsers::product);
    }
}
