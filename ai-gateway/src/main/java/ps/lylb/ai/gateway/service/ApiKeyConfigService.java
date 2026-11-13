package ps.lylb.ai.gateway.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Service;
import ps.lylb.ai.gateway.model.entity.ApiKeyConfig;
import ps.lylb.ai.gateway.model.request.ApiKeyCreateRequest;
import ps.lylb.ai.gateway.model.request.ApiKeyPageQueryRequest;
import ps.lylb.ai.gateway.model.request.ApiKeyUpdateRequest;
import ps.lylb.ai.gateway.model.response.ApiKeyConfigResponse;
import ps.lylb.ai.gateway.model.response.GatewayPageResponse;
import ps.lylb.ai.gateway.repository.ApiKeyConfigRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

/**
 * API Key 配置管理服务 — CRUD + Redis 缓存清理
 */
@Slf4j
@Service
public class ApiKeyConfigService {

    private static final String API_KEY_PREFIX = "ai:gateway:apikey:";

    @Resource
    private ApiKeyConfigRepository apiKeyConfigRepository;

    @Resource
    private ReactiveRedisTemplate<String, String> reactiveRedisTemplate;

    /**
     * 创建 API Key
     * 生成 ak-{32位随机} + caller_{uuid}，保存后返回完整 Response
     */
    public Mono<ApiKeyConfigResponse> create(ApiKeyCreateRequest request) {
        if (StrUtil.isBlank(request.getCallerName())) {
            return Mono.error(new IllegalArgumentException("调用方名称不能为空"));
        }
        if (request.getCallerName().length() > 100) {
            return Mono.error(new IllegalArgumentException("调用方名称长度不能超过100"));
        }

        ApiKeyConfig config = new ApiKeyConfig();
        config.setId(IdUtil.getSnowflake(0, 0).nextId());
        config.setApiKey("ak-" + RandomUtil.randomString(32));
        config.setCallerId("caller_" + IdUtil.fastSimpleUUID());
        config.setCallerName(request.getCallerName());
        config.setStatus(request.getStatus() != null ? request.getStatus() : 1);
        config.setRateLimit(request.getRateLimit() != null ? request.getRateLimit() : 20);
        config.setIpWhitelist(request.getIpWhitelist());
        config.setIsDeleted(0);
        config.setCreateTime(LocalDateTime.now());
        config.setUpdateTime(LocalDateTime.now());

        return apiKeyConfigRepository.save(config)
                .map(this::convertFull);
    }

    /**
     * 更新 API Key 配置
     * 更新后清除 Redis 缓存
     */
    public Mono<ApiKeyConfigResponse> update(ApiKeyUpdateRequest request) {
        if (request.getId() == null) {
            return Mono.error(new IllegalArgumentException("id不能为空"));
        }

        return apiKeyConfigRepository.findByIdAndIsDeleted(request.getId(), 0)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("记录不存在")))
                .flatMap(config -> {
                    if (request.getCallerName() != null) {
                        config.setCallerName(request.getCallerName());
                    }
                    if (request.getStatus() != null) {
                        config.setStatus(request.getStatus());
                    }
                    if (request.getRateLimit() != null) {
                        config.setRateLimit(request.getRateLimit());
                    }
                    if (request.getIpWhitelist() != null) {
                        config.setIpWhitelist(request.getIpWhitelist());
                    }
                    config.setUpdateTime(LocalDateTime.now());

                    return apiKeyConfigRepository.save(config)
                            .flatMap(saved -> deleteCache(saved.getApiKey())
                                    .thenReturn(saved));
                })
                .map(this::convert);
    }

    /**
     * 逻辑删除 API Key
     * 删除后清除 Redis 缓存
     */
    public Mono<Void> deleteById(Long id) {
        return apiKeyConfigRepository.findByIdAndIsDeleted(id, 0)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("记录不存在")))
                .flatMap(config -> {
                    config.setIsDeleted(1);
                    config.setUpdateTime(LocalDateTime.now());
                    return apiKeyConfigRepository.save(config)
                            .flatMap(saved -> deleteCache(saved.getApiKey()));
                })
                .then();
    }

    /**
     * 根据ID查询详情（apiKey 脱敏）
     */
    public Mono<ApiKeyConfigResponse> getById(Long id) {
        return apiKeyConfigRepository.findByIdAndIsDeleted(id, 0)
                .map(this::convert);
    }

    /**
     * 分页查询
     */
    public Mono<GatewayPageResponse<ApiKeyConfigResponse>> page(ApiKeyPageQueryRequest request) {
        int pageNum = request.getPageNum() != null ? request.getPageNum() : 1;
        int pageSize = request.getPageSize() != null ? request.getPageSize() : 10;
        PageRequest pageable = PageRequest.of(pageNum - 1, pageSize);

        boolean hasKeyword = StrUtil.isNotBlank(request.getKeyword());

        Mono<Long> countMono = hasKeyword
                ? apiKeyConfigRepository.countByIsDeletedAndCallerNameContaining(0, request.getKeyword())
                : apiKeyConfigRepository.countByIsDeleted(0);

        Flux<ApiKeyConfig> dataFlux = hasKeyword
                ? apiKeyConfigRepository.findByIsDeletedAndCallerNameContainingOrderByCreateTimeDesc(
                        0, request.getKeyword(), pageable)
                : apiKeyConfigRepository.findByIsDeletedOrderByCreateTimeDesc(0, pageable);

        return countMono.zipWith(dataFlux.collectList())
                .map(tuple -> {
                    List<ApiKeyConfigResponse> list = tuple.getT2().stream()
                            .map(this::convert)
                            .collect(Collectors.toList());
                    return GatewayPageResponse.of(tuple.getT1(), list);
                });
    }

    /**
     * 转换为 Response（apiKey 脱敏）
     */
    private ApiKeyConfigResponse convert(ApiKeyConfig config) {
        return ApiKeyConfigResponse.builder()
                .id(config.getId())
                .apiKey(maskApiKey(config.getApiKey()))
                .callerId(config.getCallerId())
                .callerName(config.getCallerName())
                .status(config.getStatus())
                .rateLimit(config.getRateLimit())
                .ipWhitelist(config.getIpWhitelist())
                .createTime(toTimestamp(config.getCreateTime()))
                .updateTime(toTimestamp(config.getUpdateTime()))
                .build();
    }

    /**
     * 转换为 Response（完整 apiKey，用于创建返回）
     */
    private ApiKeyConfigResponse convertFull(ApiKeyConfig config) {
        return ApiKeyConfigResponse.builder()
                .id(config.getId())
                .apiKey(config.getApiKey())
                .callerId(config.getCallerId())
                .callerName(config.getCallerName())
                .status(config.getStatus())
                .rateLimit(config.getRateLimit())
                .ipWhitelist(config.getIpWhitelist())
                .createTime(toTimestamp(config.getCreateTime()))
                .updateTime(toTimestamp(config.getUpdateTime()))
                .build();
    }

    /**
     * apiKey 脱敏：ak-a1b2****
     */
    private String maskApiKey(String apiKey) {
        if (StrUtil.isBlank(apiKey) || apiKey.length() <= 4) {
            return "****";
        }
        return apiKey.substring(0, 4) + "****";
    }

    /**
     * LocalDateTime → 时间戳（毫秒）
     */
    private Long toTimestamp(LocalDateTime dateTime) {
        if (dateTime == null) {
            return null;
        }
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    /**
     * 删除 Redis 缓存
     */
    private Mono<Long> deleteCache(String apiKey) {
        String redisKey = API_KEY_PREFIX + apiKey;
        return reactiveRedisTemplate.delete(redisKey)
                .doOnNext(deleted -> {
                    if (deleted > 0) {
                        log.info("[Gateway] 清除API Key缓存, apiKey={}", maskApiKey(apiKey));
                    }
                });
    }
}
