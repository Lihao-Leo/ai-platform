package ps.lylb.ai.guide.biz.ratelimit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.model.constants.RedisKeyConstants;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;

/**
 * 业务级限流服务（L1）
 * Redis + Lua 令牌桶（毫秒级补充），按 userId 限流；
 * Redis 不可用时 fail-open（网关已有一层限流兜底）
 */
@Slf4j
@Service
public class RateLimitService {

    /**
     * 令牌桶 Lua：KEYS[1]=桶key，ARGV[1]=容量，ARGV[2]=每秒速率，ARGV[3]=请求数(1)
     * 返回 1=放行 0=拒绝
     */
    private static final String TOKEN_BUCKET_LUA =
            "local key = KEYS[1] " +
            "local capacity = tonumber(ARGV[1]) " +
            "local rate = tonumber(ARGV[2]) " +
            "local requested = tonumber(ARGV[3]) " +
            "local bucket = redis.call('HMGET', key, 'tokens', 'last_refill') " +
            "local tokens = tonumber(bucket[1]) or capacity " +
            "local lastRefill = tonumber(bucket[2]) or 0 " +
            "local now = tonumber(ARGV[4]) " +
            "local delta = math.max(0, now - lastRefill) " +
            "tokens = math.min(capacity, tokens + delta * rate / 1000) " +
            "local allowed = 0 " +
            "if tokens >= requested then " +
            "  tokens = tokens - requested " +
            "  allowed = 1 " +
            "end " +
            "redis.call('HMSET', key, 'tokens', tokens, 'last_refill', now) " +
            "redis.call('EXPIRE', key, 1800) " +
            "return allowed";

    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>(TOKEN_BUCKET_LUA, Long.class);

    @Value("${guide.ratelimit.capacity:20}")
    private int capacity;

    @Value("${guide.ratelimit.rate:20}")
    private int rate;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 尝试获取令牌
     *
     * @return true=放行
     */
    public boolean tryAcquire(String userId) {
        try {
            String key = String.format(RedisKeyConstants.RATE_LIMIT_KEY, userId);
            List<String> keys = Collections.singletonList(key);
            Long allowed = stringRedisTemplate.execute(SCRIPT, keys,
                    String.valueOf(capacity), String.valueOf(rate), "1",
                    String.valueOf(System.currentTimeMillis()));
            return allowed != null && allowed == 1L;
        } catch (Exception e) {
            log.warn("限流判断失败，fail-open: userId={}, {}", userId, e.getMessage());
            return true;
        }
    }
}
