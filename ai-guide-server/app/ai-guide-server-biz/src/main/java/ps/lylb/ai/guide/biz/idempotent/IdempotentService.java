package ps.lylb.ai.guide.biz.idempotent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.model.constants.RedisKeyConstants;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.time.Duration;

/**
 * 幂等服务（L1）
 * SETNX messageId 抢占 + 首次结果缓存重放；Redis 不可用时 fail-open（不阻断主链路）
 */
@Slf4j
@Service
public class IdempotentService {

    private static final String PROCESSING = "PROCESSING";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 尝试抢占处理权
     *
     * @return true=首次请求（本实例获得处理权）；false=重复请求
     */
    public boolean tryAcquire(String messageId) {
        try {
            String key = String.format(RedisKeyConstants.IDEMPOTENT_KEY, messageId);
            Boolean ok = stringRedisTemplate.opsForValue().setIfAbsent(key, PROCESSING,
                    Duration.ofSeconds(RedisKeyConstants.IDEMPOTENT_TTL_SECONDS));
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            log.warn("幂等抢占失败，fail-open: messageId={}, {}", messageId, e.getMessage());
            return true;
        }
    }

    /**
     * 缓存首次处理结果（重放请求返回同一结果）
     */
    public void cacheResult(String messageId, Object response) {
        try {
            String key = String.format(RedisKeyConstants.IDEMPOTENT_KEY, messageId);
            stringRedisTemplate.opsForValue().set(key, JsonUtil.toJson(response),
                    Duration.ofSeconds(RedisKeyConstants.IDEMPOTENT_TTL_SECONDS));
        } catch (Exception e) {
            log.warn("幂等结果缓存失败: messageId={}, {}", messageId, e.getMessage());
        }
    }

    /**
     * 重放请求取首次结果
     *
     * @return 首次结果JSON；PROCESSING 表示处理中；null 表示无缓存（已过期，允许重新处理）
     */
    public String getCachedResult(String messageId) {
        try {
            return stringRedisTemplate.opsForValue().get(
                    String.format(RedisKeyConstants.IDEMPOTENT_KEY, messageId));
        } catch (Exception e) {
            log.warn("幂等缓存读取失败: messageId={}, {}", messageId, e.getMessage());
            return null;
        }
    }
}
