package ps.lylb.ai.knowledge.biz;

import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigCreateRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigPageRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigUpdateRequest;
import ps.lylb.ai.knowledge.model.vo.KnowledgeConfigVO;
import ps.lylb.ai.knowledge.service.KnowledgeConfigService;
import ps.lylb.ai.knowledge.util.PageResponse;

import javax.annotation.Resource;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 知识库配置 业务编排（Redis Cache Aside）
 */
@Slf4j
@Service
public class KnowledgeConfigBiz {

    private static final String CACHE_KEY_PREFIX = "ai:knowledge:config:";
    private static final long CACHE_TTL_MINUTES = 30;

    @Resource
    private KnowledgeConfigService knowledgeConfigService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public Long createConfig(KnowledgeConfigCreateRequest request) {
        Long id = knowledgeConfigService.create(request);
        return id;
    }

    public void updateConfig(KnowledgeConfigUpdateRequest request) {
        knowledgeConfigService.update(request);
        deleteCache(request.getId());
    }

    public KnowledgeConfigVO getConfig(Long id) {
        String cacheKey = CACHE_KEY_PREFIX + id;
        String cached = stringRedisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            KnowledgeConfigVO vo = JSON.parseObject(cached, KnowledgeConfigVO.class);
            vo.setQuerySql(null);
            return vo;
        }
        KnowledgeConfigVO vo = knowledgeConfigService.getById(id);
        if (vo != null) {
            stringRedisTemplate.opsForValue().set(cacheKey, JSON.toJSONString(vo), CACHE_TTL_MINUTES, TimeUnit.MINUTES);
            vo.setQuerySql(null);
        }
        return vo;
    }

    public PageResponse<KnowledgeConfigVO> pageConfig(KnowledgeConfigPageRequest request) {
        PageResponse<KnowledgeConfigVO> response = knowledgeConfigService.page(request);
        if (response.getList() != null) {
            response.getList().forEach(vo -> vo.setQuerySql(null));
        }
        return response;
    }

    public void deleteConfig(Long id) {
        knowledgeConfigService.deleteById(id);
        deleteCache(id);
    }

    private void deleteCache(Long id) {
        String cacheKey = CACHE_KEY_PREFIX + id;
        stringRedisTemplate.delete(cacheKey);
    }
}
