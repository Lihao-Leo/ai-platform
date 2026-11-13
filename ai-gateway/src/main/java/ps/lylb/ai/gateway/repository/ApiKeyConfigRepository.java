package ps.lylb.ai.gateway.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import ps.lylb.ai.gateway.model.entity.ApiKeyConfig;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * API密钥配置 Repository
 */
public interface ApiKeyConfigRepository extends ReactiveCrudRepository<ApiKeyConfig, Long> {

    /**
     * 根据API Key查询有效配置
     */
    Mono<ApiKeyConfig> findByApiKeyAndIsDeleted(String apiKey, Integer isDeleted);

    /**
     * 根据ID查询有效配置
     */
    Mono<ApiKeyConfig> findByIdAndIsDeleted(Long id, Integer isDeleted);

    /**
     * 统计有效记录总数
     */
    Mono<Long> countByIsDeleted(Integer isDeleted);

    /**
     * 按关键字搜索有效记录总数
     */
    Mono<Long> countByIsDeletedAndCallerNameContaining(Integer isDeleted, String keyword);

    /**
     * 分页查询有效记录（无关键字）
     */
    Flux<ApiKeyConfig> findByIsDeletedOrderByCreateTimeDesc(Integer isDeleted, Pageable pageable);

    /**
     * 按关键字分页搜索有效记录
     */
    Flux<ApiKeyConfig> findByIsDeletedAndCallerNameContainingOrderByCreateTimeDesc(
            Integer isDeleted, String keyword, Pageable pageable);
}
