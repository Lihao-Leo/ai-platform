package ps.lylb.ai.guide.integration.mock;

import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.StockFact;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mock 样例数据单一来源
 * 10 SKU + 3 活动，覆盖核验分支：正常/下架/不在本店/库存0/价格缺失/活动已结束/未开始
 */

/** Mock 样例数据单一来源 */
@lombok.extern.slf4j.Slf4j
public final class MockFactDataHolder {

    private static final Map<String, ProductFact> PRODUCTS = new HashMap<>();
    private static final Map<String, PriceFact> PRICES = new HashMap<>();
    private static final Map<String, StockFact> STOCKS = new HashMap<>();
    private static final Map<String, ActivityFact> ACTIVITIES = new HashMap<>();

    static {
        // P001 保湿面霜：全链路正常样例（本店有货有价）
        registerProduct("P001", "焕活保湿面霜 50g", "泊蕊", "面霜", "ON_SALE", "*");
        registerPrice("P001", "259.00", "299.00");
        registerStock("P001", 15);

        // P002 美白精华
        registerProduct("P002", "焕白亮肤精华 30ml", "皓研", "精华", "ON_SALE", "*");
        registerPrice("P002", "329.00", null);
        registerStock("P002", 8);

        // P003 防晒乳：已下架 → 核验剔除 OFF_SHELF
        registerProduct("P003", "清透防晒乳 SPF50", "澄研", "防晒", "OFF_SALE", "*");
        registerPrice("P003", "159.00", null);
        registerStock("P003", 0);

        // P004 洗面奶：库存 0 → 保留商品但话术改调货
        registerProduct("P004", "氨基酸洁面乳 120g", "素漾", "洗面奶", "ON_SALE", "*");
        registerPrice("P004", "49.00", "59.00");
        registerStock("P004", 0);

        // P005 保湿化妆水
        registerProduct("P005", "舒缓保湿化妆水 200ml", "泉研", "爽肤水", "ON_SALE", "*");
        registerPrice("P005", "199.00", null);
        registerStock("P005", 20);

        // P006 控油洁面：价格缺失 → forbidden_topics 禁提价格
        registerProduct("P006", "控油净颜洁面 100g", "康芙", "洁面", "ON_SALE", "*");
        registerPrice("P006", null, null);
        registerStock("P006", 5);

        // P007 儿童面霜：仅 S002 有售 → S001 请求剔除 NOT_IN_STORE
        registerProduct("P007", "宝贝滋养面霜 40g", "泊蕊", "面霜", "ON_SALE", "S002");
        registerPrice("P007", "89.00", null);
        registerStock("P007", 3);

        // P008~P010 补充品类覆盖
        registerProduct("P008", "维生素C咀嚼片 60粒", "芸朵", "保健品", "ON_SALE", "*");
        registerPrice("P008", "129.00", "149.00");
        registerStock("P008", 50);

        registerProduct("P009", "婴儿纸尿裤 L码 56片", "星野", "纸尿裤", "ON_SALE", "*");
        registerPrice("P009", "99.00", null);
        registerStock("P009", 100);

        registerProduct("P010", "紧致抗皱眼霜 15g", "澜雪", "眼霜", "ON_SALE", "*");
        registerPrice("P010", "459.00", null);
        registerStock("P010", 2);

        // A001 本店专属活动：进行中
        registerActivity("A001", "满199减30", "全场护肤满199减30，本店专属", "ONGOING",
                LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(7), "S001");

        // A002 会员日活动：未开始（可提及但注明档期）
        registerActivity("A002", "会员日8折", "会员专享8折，即将开始", "UPCOMING",
                LocalDateTime.now().plusHours(1), LocalDateTime.now().plusDays(2), "*");

        // A003 秒杀：已结束 → 核验剔除 ACTIVITY_ENDED
        registerActivity("A003", "限时秒杀", "爆款直降", "ENDED",
                LocalDateTime.now().minusDays(3), LocalDateTime.now().minusDays(1), "*");

        // 加载演示商品 mock（与 ads_product_v 表结构对齐的合成演示数据，价格/库存为编造值；
        // 商品中心 API 对接后由真实 FactClient 替代）
        loadRealProducts();
    }

    /**
     * 从 classpath:mock/mock-products.json 加载合成演示商品数据
     */
    private static void loadRealProducts() {
        try (java.io.InputStream is = MockFactDataHolder.class
                .getClassLoader().getResourceAsStream("mock/mock-products.json")) {
            if (is == null) {
                log.warn("mock/mock-products.json 不存在，跳过演示商品 mock 加载");
                return;
            }
            String json = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            List<com.alibaba.fastjson.JSONObject> arr = com.alibaba.fastjson.JSON.parseArray(json,
                    com.alibaba.fastjson.JSONObject.class);
            for (com.alibaba.fastjson.JSONObject p : arr) {
                String id = p.getString("id");
                String name = p.getString("name");
                String category = p.getString("category");
                registerProduct(id, name, firstWord(name), category, "ON_SALE", "*");
                registerPrice(id, p.getString("price"), null);
                registerStock(id, p.getInteger("stock") == null ? 20 : p.getInteger("stock"));
            }
            log.info("[mock] 演示商品 mock 加载: {} 条", arr.size());
        } catch (Exception e) {
            log.warn("[mock] 演示商品加载失败(忽略): {}", e.getMessage());
        }
    }

    private static String firstWord(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        String[] parts = name.split(" ");
        return parts[0];
    }

    private MockFactDataHolder() {
    }

    private static void registerProduct(String skuId, String title, String brand, String category,
                                        String saleStatus, String storeScope) {
        ProductFact fact = new ProductFact();
        fact.setSkuId(skuId);
        fact.setTitle(title);
        fact.setBrand(brand);
        fact.setCategory(category);
        fact.setSaleStatus(saleStatus);
        fact.setStoreScope(storeScope);
        PRODUCTS.put(skuId, fact);
    }

    private static void registerPrice(String skuId, String price, String originalPrice) {
        PriceFact fact = new PriceFact();
        fact.setSkuId(skuId);
        fact.setPrice(price == null ? null : new BigDecimal(price));
        fact.setOriginalPrice(originalPrice == null ? null : new BigDecimal(originalPrice));
        PRICES.put(skuId, fact);
    }

    private static void registerStock(String skuId, Integer quantity) {
        StockFact fact = new StockFact();
        fact.setSkuId(skuId);
        fact.setStoreCode("*");
        fact.setQuantity(quantity);
        STOCKS.put(skuId, fact);
    }

    private static void registerActivity(String activityId, String title, String description, String phase,
                                        LocalDateTime startAt, LocalDateTime endAt, String storeScope) {
        ActivityFact fact = new ActivityFact();
        fact.setActivityId(activityId);
        fact.setTitle(title);
        fact.setDescription(description);
        fact.setPhase(phase);
        fact.setStartAt(startAt);
        fact.setEndAt(endAt);
        fact.setStoreScope(storeScope);
        ACTIVITIES.put(activityId, fact);
    }

    public static ProductFact product(String skuId) {
        return PRODUCTS.get(skuId);
    }

    public static PriceFact price(String skuId) {
        return PRICES.get(skuId);
    }

    public static StockFact stock(String skuId, String storeCode) {
        StockFact fact = STOCKS.get(skuId);
        if (fact != null && storeCode != null && !storeCode.equals(fact.getStoreCode())) {
            StockFact copy = new StockFact();
            copy.setSkuId(fact.getSkuId());
            copy.setStoreCode(storeCode);
            copy.setQuantity(fact.getQuantity());
            return copy;
        }
        return fact;
    }

    public static ActivityFact activity(String activityId) {
        return ACTIVITIES.get(activityId);
    }

    public static List<ProductFact> allProducts() {
        return new ArrayList<>(PRODUCTS.values());
    }

    public static List<ActivityFact> allActivities() {
        return new ArrayList<>(ACTIVITIES.values());
    }
}
