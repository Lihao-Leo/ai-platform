package ps.lylb.ai.guide.model.constants;

/**
 * Redis Key 常量
 * 规范：ai:{service}:{module}:{identifier}，全部必须设置 TTL
 */
public final class RedisKeyConstants {

    private RedisKeyConstants() {}

    /** 会话状态：ai:guide:session:{sessionId}，TTL 30min */
    public static final String SESSION_KEY = "ai:guide:session:%s";
    /** 会话状态 TTL（秒） */
    public static final long SESSION_TTL_SECONDS = 30 * 60;

    /** 幂等键：ai:guide:idempotent:{messageId}，TTL 10min */
    public static final String IDEMPOTENT_KEY = "ai:guide:idempotent:%s";
    /** 幂等 TTL（秒） */
    public static final long IDEMPOTENT_TTL_SECONDS = 10 * 60;

    /** FAQ 缓存：ai:guide:faq:{questionHash}，TTL 10min */
    public static final String FAQ_KEY = "ai:guide:faq:%s";
    /** FAQ TTL（秒） */
    public static final long FAQ_TTL_SECONDS = 10 * 60;

    /** 商品事实：ai:guide:fact:product:{storeCode}:{skuId}，TTL 300s（上下架/门店可售） */
    public static final String FACT_PRODUCT_KEY = "ai:guide:fact:product:%s:%s";
    /** 价格事实：ai:guide:fact:price:{skuId}，TTL 60s */
    public static final String FACT_PRICE_KEY = "ai:guide:fact:price:%s";
    /** 库存事实：ai:guide:fact:stock:{storeCode}:{skuId}，TTL 30s */
    public static final String FACT_STOCK_KEY = "ai:guide:fact:stock:%s:%s";
    /** 活动事实：ai:guide:fact:activity:{activityId}，TTL 300s（档期边界内绕过） */
    public static final String FACT_ACTIVITY_KEY = "ai:guide:fact:activity:%s";

    /** 业务级限流：ai:guide:ratelimit:{userId}（Lua 令牌桶自管 TTL） */
    public static final String RATE_LIMIT_KEY = "ai:guide:ratelimit:%s";

    /** 规则配置版本号：ai:guide:rule:version */
    public static final String RULE_VERSION_KEY = "ai:guide:rule:version";
}
