package ps.lylb.ai.api.server.integration.partner;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * partner access_token 获取与缓存。
 *
 * <p>缓存放入 Redis（多实例共享）：key={@code ai-api-server:partner:token:{appId}}，
 * TTL={@code expires_in - 300s}。换 token 时用 SETNX 分布式锁避免缓存击穿；
 * 未抢到锁的实例短暂等待后重读缓存。
 *
 * <p>不做 Redis 故障降级：Redis 不可用时异常直接抛出。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Slf4j
@Service
public class PartnerTokenService {

    /**
     * 提前刷新余量(秒)，避免临界过期
     */
    private static final long REFRESH_AHEAD_SECONDS = 300L;

    /**
     * 锁持有时间(秒)，需大于一次换 token 的耗时
     */
    private static final long LOCK_HOLD_SECONDS = 10L;

    /**
     * 抢锁失败时的等待总时长(毫秒)
     */
    private static final long LOCK_WAIT_TOTAL_MS = 3000L;

    /**
     * 抢锁失败时的等待步长(毫秒)
     */
    private static final long LOCK_WAIT_INTERVAL_MS = 300L;

    private static final String CACHE_KEY_PREFIX = "ai-api-server:partner:token:";

    private static final String LOCK_KEY_PREFIX = "ai-api-server:partner:token:lock:";

    /**
     * 释放锁的 CAS 脚本：仅当 value 仍是自己时才删除，避免误删别人的锁。
     */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final PartnerProperties props;

    private final StringRedisTemplate redisTemplate;

    public PartnerTokenService(PartnerProperties props, StringRedisTemplate redisTemplate) {
        this.props = props;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 获取有效 access_token，命中 Redis 缓存则复用。
     */
    public String getAccessToken() {
        String token = redisTemplate.opsForValue().get(cacheKey());
        if (token != null) {
            return token;
        }
        return fetchWithLock();
    }

    /**
     * 强制刷新 token（业务接口 401 时调用）：先删缓存再换，避免 double-check 命中旧 token。
     */
    public String refresh() {
        redisTemplate.delete(cacheKey());
        return fetchWithLock();
    }

    private String fetchWithLock() {
        String lockValue = UUID.randomUUID().toString();
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(
                lockKey(), lockValue, LOCK_HOLD_SECONDS, TimeUnit.SECONDS);
        if (Boolean.TRUE.equals(locked)) {
            try {
                // double check：可能别的实例刚换完并写回缓存
                String token = redisTemplate.opsForValue().get(cacheKey());
                if (token != null) {
                    return token;
                }
                return fetchAndCache();
            } finally {
                redisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(lockKey()), lockValue);
            }
        }
        // 未抢到锁：别的实例正在换 token，短暂等待后重读缓存
        long deadline = System.currentTimeMillis() + LOCK_WAIT_TOTAL_MS;
        while (System.currentTimeMillis() < deadline) {
            sleepQuietly(LOCK_WAIT_INTERVAL_MS);
            String token = redisTemplate.opsForValue().get(cacheKey());
            if (token != null) {
                return token;
            }
        }
        // 等待超时仍未拿到：直接换（极少数情况；服务端按 appId 去重 token，无副作用）
        return fetchAndCache();
    }

    private String fetchAndCache() {
        long timestamp = System.currentTimeMillis();
        String sign = PartnerSignUtil.tokenSign(props.getAppId(), timestamp, props.getSecret());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("appId", props.getAppId());
        body.put("timestamp", timestamp);
        body.put("sign", sign);
        String url = props.getBaseUrl() + props.getTokenPath();
        log.info("partner fetch token, appId={}, url={}", props.getAppId(), url);
        try (HttpResponse response = HttpRequest.post(url)
                .header("Content-Type", "application/json")
                .timeout(props.getReadTimeoutMs())
                .body(JSON.toJSONString(body))
                .execute()) {
            if (response.getStatus() != 200) {
                throw new RuntimeException("获取 token 失败, HTTP " + response.getStatus() + ": " + response.body());
            }
            JSONObject json = JSON.parseObject(response.body());
            String token = json.getString("access_token");
            long expiresIn = json.getLongValue("expires_in");
            if (token == null || token.isEmpty()) {
                throw new RuntimeException("获取 token 失败, 响应无 access_token: " + response.body());
            }
            long ttlSeconds = Math.max(expiresIn - REFRESH_AHEAD_SECONDS, 1L);
            redisTemplate.opsForValue().set(cacheKey(), token, ttlSeconds, TimeUnit.SECONDS);
            log.info("partner token cached, appId={}, expiresIn={}s", props.getAppId(), expiresIn);
            return token;
        }
    }

    private String cacheKey() {
        return CACHE_KEY_PREFIX + props.getAppId();
    }

    private String lockKey() {
        return LOCK_KEY_PREFIX + props.getAppId();
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
