package ps.lylb.ai.gateway.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Service;
import ps.lylb.ai.gateway.model.entity.ApiKeyConfig;
import ps.lylb.ai.gateway.repository.ApiKeyConfigRepository;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * API Key 服务 — 缓存查询 + Single-Flight 防击穿
 *
 * 查询链路: Redis → DB → 回写 Redis
 * 同一个 apiKey 的并发查询只执行一次 DB 查询，其余复用结果
 */
@Slf4j
@Service
public class ApiKeyService {

    private static final String API_KEY_PREFIX = "ai:gateway:apikey:";
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);

    @Resource
    private ReactiveRedisTemplate<String, String> reactiveRedisTemplate;

    @Resource
    private ApiKeyConfigRepository apiKeyConfigRepository;

    /** Single-Flight: 同一个 apiKey 的在途查询，保证并发时只查一次 DB */
    private final ConcurrentHashMap<String, Mono<String>> inflightQueries = new ConcurrentHashMap<>();

    /**
     * 根据 API Key 获取 callerId
     * 1. 先查 Redis 缓存
     * 2. 缓存未命中 → 加锁查 DB（同一 key 只允许一个在途查询）
     * 3. DB 命中 → 回写 Redis → 返回 callerId
     * 4. DB 未命中 → 返回空（不缓存空结果）
     */
    public Mono<String> getCallerId(String apiKey) {
        String redisKey = API_KEY_PREFIX + apiKey;

        return reactiveRedisTemplate.opsForValue().get(redisKey)
                .switchIfEmpty(queryFromDbWithSingleFlight(apiKey));
    }

    /**
     * 根据 API Key 获取完整配置（用于限流等场景）
     */
    public Mono<ApiKeyConfig> getApiKeyConfig(String apiKey) {
        return apiKeyConfigRepository.findByApiKeyAndIsDeleted(apiKey, 0)
                .filter(config -> config.getStatus() == 1);
    }

    private Mono<String> queryFromDbWithSingleFlight(String apiKey) {
        return Mono.defer(() -> {
            // computeIfAbsent 保证同一 apiKey 只创建一个 Mono
            Mono<String> query = inflightQueries.computeIfAbsent(apiKey, key -> {
                log.info("[Gateway] 缓存未命中, 查询数据库, apiKey={}", key);
                return apiKeyConfigRepository.findByApiKeyAndIsDeleted(key, 0)
                        .flatMap(config -> {
                            if (config.getStatus() != 1) {
                                return Mono.<String>empty();
                            }
                            String redisKey = API_KEY_PREFIX + key;
                            return reactiveRedisTemplate.opsForValue()
                                    .set(redisKey, config.getCallerId(), CACHE_TTL)
                                    .thenReturn(config.getCallerId());
                        })
                        .cache()
                        .doFinally(signal -> inflightQueries.remove(key));
            });
            return query;
        });
    }
}
