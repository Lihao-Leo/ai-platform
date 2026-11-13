package ps.lylb.ai.guide.integration.fact.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.StockFact;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 事实回源 HTTP 调用基类
 * 约定批量接口契约（与商品中心对接时确认，见方案待确认#7）：
 * POST {baseUrl}/batchQuery  body: {"ids":[...], "storeCode":"..."}
 * resp: {"code":200,"data":{ "<id>": {...事实字段...} }}
 */
@Slf4j
public abstract class AbstractHttpFactClient {

    @Resource(name = "factRestTemplate")
    protected RestTemplate factRestTemplate;

    protected static final String SALE_STATUS_KEY = "saleStatus";
    protected static final String TITLE_KEY = "title";
    protected static final String BRAND_KEY = "brand";
    protected static final String CATEGORY_KEY = "category";
    protected static final String STORE_SCOPE_KEY = "storeScope";
    protected static final String PRICE_KEY = "price";
    protected static final String ORIGINAL_PRICE_KEY = "originalPrice";
    protected static final String QUANTITY_KEY = "quantity";
    protected static final String PHASE_KEY = "phase";
    protected static final String START_AT_KEY = "startAt";
    protected static final String END_AT_KEY = "endAt";
    protected static final String DESCRIPTION_KEY = "description";

    /**
     * 批量调用并转为类型化结果
     */
    protected <T> Map<String, T> execute(String baseUrl, String path, List<String> ids,
                                         String storeCode, FactParser<T> parser) {
        if (ids == null || ids.isEmpty()) {
            return new HashMap<>();
        }
        String url = baseUrl + path;
        Map<String, Object> body = new HashMap<>();
        body.put("ids", ids);
        if (storeCode != null) {
            body.put("storeCode", storeCode);
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            ResponseEntity<String> resp = factRestTemplate.exchange(url, org.springframework.http.HttpMethod.POST,
                    new HttpEntity<>(JsonUtil.toJson(body), headers), String.class);
            if (!resp.getStatusCode().is2xxSuccessful() || !org.springframework.util.StringUtils.hasText(resp.getBody())) {
                throw new BusinessException("事实接口响应异常: " + url);
            }
            Map<String, Object> data = extractData(resp.getBody());
            Map<String, T> result = new HashMap<>(ids.size() * 2);
            for (String id : ids) {
                Object row = data.get(id);
                if (row != null) {
                    T parsed = parser.parse(id, (Map<String, Object>) row);
                    if (parsed != null) {
                        result.put(id, parsed);
                    }
                }
            }
            return result;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // 核验失败不猜测：由上层按 UNKNOWN 处理
            log.error("事实接口调用失败: url={}, {}", url, e.getMessage());
            throw new BusinessException("事实接口调用失败: " + e.getMessage());
        }
    }

    private Map<String, Object> extractData(String respBody) {
        Map<String, Object> root = JsonUtil.fromJson(respBody,
                new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                });
        if (root == null) {
            throw new BusinessException("事实接口响应解析失败");
        }
        Object data = root.get("data");
        if (data instanceof Map) {
            return (Map<String, Object>) data;
        }
        throw new BusinessException("事实接口响应缺少data");
    }

    protected interface FactParser<T> {
        T parse(String id, Map<String, Object> row);
    }

    protected static class Parsers {
        private Parsers() {
        }

        static ProductFact product(String id, Map<String, Object> row) {
            ProductFact fact = new ProductFact();
            fact.setSkuId(id);
            fact.setTitle(str(row, TITLE_KEY));
            fact.setBrand(str(row, BRAND_KEY));
            fact.setCategory(str(row, CATEGORY_KEY));
            fact.setSaleStatus(str(row, SALE_STATUS_KEY));
            fact.setStoreScope(str(row, STORE_SCOPE_KEY) == null ? "*" : str(row, STORE_SCOPE_KEY));
            return fact;
        }

        static PriceFact price(String id, Map<String, Object> row) {
            PriceFact fact = new PriceFact();
            fact.setSkuId(id);
            fact.setPrice(dec(row, PRICE_KEY));
            fact.setOriginalPrice(dec(row, ORIGINAL_PRICE_KEY));
            return fact;
        }

        static StockFact stock(String id, Map<String, Object> row) {
            StockFact fact = new StockFact();
            fact.setSkuId(id);
            Object quantity = row.get(QUANTITY_KEY);
            fact.setQuantity(quantity == null ? null : Integer.valueOf(String.valueOf(quantity)));
            return fact;
        }

        static ActivityFact activity(String id, Map<String, Object> row) {
            ActivityFact fact = new ActivityFact();
            fact.setActivityId(id);
            fact.setTitle(str(row, TITLE_KEY));
            fact.setDescription(str(row, DESCRIPTION_KEY));
            fact.setPhase(str(row, PHASE_KEY));
            fact.setStoreScope(str(row, STORE_SCOPE_KEY) == null ? "*" : str(row, STORE_SCOPE_KEY));
            return fact;
        }
    }

    protected static String str(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : String.valueOf(value);
    }

    protected static java.math.BigDecimal dec(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value == null || String.valueOf(value).isEmpty() || "null".equalsIgnoreCase(String.valueOf(value))) {
            return null;
        }
        return new java.math.BigDecimal(String.valueOf(value));
    }
}
