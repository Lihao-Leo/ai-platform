package ps.lylb.ai.guide.service.faq.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.dal.dataobject.FaqCacheDO;
import ps.lylb.ai.guide.dal.mapper.FaqCacheMapper;
import ps.lylb.ai.guide.model.constants.RedisKeyConstants;
import ps.lylb.ai.guide.model.request.admin.FaqCreateRequest;
import ps.lylb.ai.guide.model.request.admin.FaqPageRequest;
import ps.lylb.ai.guide.model.request.admin.FaqUpdateRequest;
import ps.lylb.ai.guide.model.response.FaqVO;
import ps.lylb.ai.guide.util.BeanHelper;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.DateUtil;
import ps.lylb.ai.guide.util.JsonUtil;
import ps.lylb.ai.guide.util.DigestUtil;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.service.faq.FaqService;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * FAQ 服务实现
 * 读路径：Redis 缓存（ai:guide:faq:{hash}，TTL 10min）→ DB（Cache Aside）
 * 命中计数异步累加（单线程执行器，不阻塞主链路）
 */
@Slf4j
@Service
public class FaqServiceImpl implements FaqService {

    /** 命中计数专用单线程（fire-and-forget，无返回值等待） */
    private static final ExecutorService HIT_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "faq-hit-counter");
        t.setDaemon(true);
        return t;
    });

    @Resource
    private FaqCacheMapper faqCacheMapper;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /** FAQ ES 检索器（问法变体容错，faq.es-enabled=true 时装配） */
    @Resource
    private org.springframework.beans.factory.ObjectProvider<ps.lylb.ai.guide.integration.es.FaqEsSearcher> faqEsSearcherProvider;

    @org.springframework.beans.factory.annotation.Value("${faq.es-match-enabled:false}")
    private boolean esMatchEnabled;

    @Override
    public Long create(FaqCreateRequest request) {
        FaqCacheDO entity = new FaqCacheDO();
        BeanHelper.copyNonNullProperties(request, entity);
        entity.setNormalizedQuestion(normalize(request.getQuestion()));
        // hash 不含门店：通用 FAQ（store_code=''）与本店 FAQ 用同一 hash，门店维度在查询时过滤
        entity.setQuestionHash(hash(entity.getNormalizedQuestion()));
        if (entity.getEnabled() == null) {
            entity.setEnabled(1);
        }
        entity.setHitCount(0);
        faqCacheMapper.insert(entity);
        syncToEs(entity);
        log.info("FAQ创建: id={}, question={}", entity.getId(), entity.getQuestion());
        return entity.getId();
    }

    @Override
    public void update(FaqUpdateRequest request) {
        FaqCacheDO entity = faqCacheMapper.selectById(request.getId());
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        BeanHelper.copyNonNullProperties(request, entity, "id");
        if (request.getQuestion() != null || request.getStoreCode() != null) {
            entity.setNormalizedQuestion(normalize(entity.getQuestion()));
            entity.setQuestionHash(hash(entity.getNormalizedQuestion()));
        }
        faqCacheMapper.updateById(entity);
        deleteCache(entity.getQuestionHash());
        syncToEs(entity);
        log.info("FAQ更新: id={}", request.getId());
    }

    @Override
    public void deleteById(Long id) {
        FaqCacheDO entity = faqCacheMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        faqCacheMapper.deleteById(id);
        deleteCache(entity.getQuestionHash());
        if (faqEsSearcherProvider.getIfAvailable() != null) {
            faqEsSearcherProvider.getIfAvailable().deleteFaq(id);
        }
        log.info("FAQ删除: id={}", id);
    }

    @Override
    public FaqVO getById(Long id) {
        FaqCacheDO entity = faqCacheMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        return convertToVO(entity);
    }

    @Override
    public PageResponse<FaqVO> page(FaqPageRequest request) {
        Page<FaqCacheDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<FaqCacheDO> result = faqCacheMapper.selectPageByCondition(page, request);
        List<FaqVO> list = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), list);
    }

    @Override
    public FaqVO match(String content, String storeCode) {
        String normalized = normalize(content);
        if (normalized.isEmpty()) {
            return null;
        }
        String questionHash = hash(normalized);
        // 缓存 key 含门店（本店与通用命中集合不同店不同）
        String cacheKey = String.format(RedisKeyConstants.FAQ_KEY, questionHash) + ":" + storeCode;
        // Cache Aside：先缓存后数据库
        try {
            String cached = stringRedisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                if ("null".equals(cached)) {
                    return null;
                }
                FaqVO vo = JsonUtil.fromJson(cached, FaqVO.class);
                if (vo != null) {
                    incrementHitAsync(vo.getId());
                }
                return vo;
            }
        } catch (Exception e) {
            log.warn("FAQ缓存读取失败，降级查库: {}", e.getMessage());
        }
        List<FaqCacheDO> hits = faqCacheMapper.selectEnabledByHash(questionHash, storeCode);
        FaqCacheDO matched = hits.isEmpty() ? null : hits.get(0);
        // 二级：ES 问法变体匹配（精确未命中时；命中即等价于 FAQ 直答数据源，答案仍来自预写表）
        if (matched == null && esMatchEnabled && faqEsSearcherProvider.getIfAvailable() != null) {
            try {
                ps.lylb.ai.guide.integration.es.FaqEsSearcher.FaqHit esHit =
                        faqEsSearcherProvider.getIfAvailable().searchTop1(normalized, storeCode);
                if (esHit != null && esHit.answer != null) {
                    FaqVO vo = new FaqVO();
                    vo.setId(esHit.id);
                    vo.setQuestion(esHit.question);
                    vo.setAnswer(esHit.answer);
                    vo.setIntentCode(esHit.intentCode);
                    vo.setStoreCode(storeCode);
                    log.info("FAQ ES 变体命中: id={}, question={}", esHit.id, esHit.question);
                    incrementHitAsync(esHit.id);
                    return vo;
                }
            } catch (Exception e) {
                log.warn("FAQ ES 变体匹配失败(仅告警): {}", e.getMessage());
            }
        }
        try {
            if (matched == null) {
                // 空值缓存 2 分钟，防穿透
                stringRedisTemplate.opsForValue().set(cacheKey, "null", Duration.ofSeconds(120));
            } else {
                FaqVO vo = convertToVO(matched);
                stringRedisTemplate.opsForValue().set(cacheKey, JsonUtil.toJson(vo),
                        Duration.ofSeconds(RedisKeyConstants.FAQ_TTL_SECONDS));
                incrementHitAsync(matched.getId());
                return vo;
            }
        } catch (Exception e) {
            log.warn("FAQ缓存回填失败: {}", e.getMessage());
        }
        return matched == null ? null : convertToVO(matched);
    }

    public void incrementHitAsync(Long faqId) {
        HIT_EXECUTOR.execute(() -> {
            try {
                faqCacheMapper.increaseHitCount(faqId);
            } catch (Exception e) {
                log.warn("FAQ命中计数失败: id={}, {}", faqId, e.getMessage());
            }
        });
    }

    @Override
    public String normalize(String content) {
        if (!StringUtils.hasText(content)) {
            return "";
        }
        String normalized = content.trim().toLowerCase();
        StringBuilder sb = new StringBuilder(normalized.length());
        for (char c : normalized.toCharArray()) {
            // 全角转半角
            if (c >= 0xFF01 && c <= 0xFF5E) {
                c = (char) (c - 0xFEE0);
            } else if (c == 0x3000) {
                c = ' ';
            }
            // 去空白与标点
            if (Character.isWhitespace(c)) {
                continue;
            }
            if (isPunctuation(c)) {
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    @Override
    public String hash(String normalizedContent) {
        // 与种子数据一致：md5(归一化问题|)，门店维度由查询条件过滤
        return DigestUtil.md5(normalizedContent + "|");
    }

    private boolean isPunctuation(char c) {
        return (c >= '!' && c <= '/') || (c >= ':' && c <= '@') || (c >= '[' && c <= '`') || (c >= '{' && c <= '~');
    }

    private void deleteCache(String questionHash) {
        try {
            stringRedisTemplate.delete(String.format(RedisKeyConstants.FAQ_KEY, questionHash));
        } catch (Exception e) {
            log.warn("FAQ缓存删除失败: {}", e.getMessage());
        }
    }

    /**
     * FAQ 同步 ES 索引（启用时；失败仅告警）
     */
    private void syncToEs(FaqCacheDO entity) {
        ps.lylb.ai.guide.integration.es.FaqEsSearcher searcher = faqEsSearcherProvider.getIfAvailable();
        if (searcher != null && entity.getEnabled() != null && entity.getEnabled() == 1) {
            searcher.indexFaq(entity.getId(), entity.getQuestion(), entity.getNormalizedQuestion(),
                    entity.getAnswer(), entity.getIntentCode(), entity.getStoreCode());
        }
    }

    private FaqVO convertToVO(FaqCacheDO entity) {
        if (entity == null) {
            return null;
        }
        FaqVO vo = new FaqVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setLastHitTime(DateUtil.toTimestamp(entity.getLastHitTime()));
        vo.setCreateTime(DateUtil.toTimestamp(entity.getCreateTime()));
        vo.setUpdateTime(DateUtil.toTimestamp(entity.getUpdateTime()));
        return vo;
    }
}
