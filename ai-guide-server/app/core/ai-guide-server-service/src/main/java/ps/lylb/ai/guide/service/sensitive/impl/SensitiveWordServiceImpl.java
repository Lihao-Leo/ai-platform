package ps.lylb.ai.guide.service.sensitive.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.dal.dataobject.SensitiveWordDO;
import ps.lylb.ai.guide.dal.mapper.SensitiveWordMapper;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordCreateRequest;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordPageRequest;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordUpdateRequest;
import ps.lylb.ai.guide.model.response.SensitiveWordVO;
import ps.lylb.ai.guide.util.BeanHelper;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.DateUtil;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.service.sensitive.SensitiveWordService;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 敏感词配置服务实现
 */
@Slf4j
@Service
public class SensitiveWordServiceImpl implements SensitiveWordService {

    @Resource
    private SensitiveWordMapper sensitiveWordMapper;

    @Override
    public Long create(SensitiveWordCreateRequest request) {
        SensitiveWordDO entity = new SensitiveWordDO();
        BeanHelper.copyNonNullProperties(request, entity);
        if (entity.getCategory() == null || entity.getCategory().isEmpty()) {
            entity.setCategory("CUSTOM");
        }
        if (entity.getEnabled() == null) {
            entity.setEnabled(1);
        }
        sensitiveWordMapper.insert(entity);
        log.info("敏感词创建: id={}, word={}", entity.getId(), entity.getWord());
        return entity.getId();
    }

    @Override
    public void update(SensitiveWordUpdateRequest request) {
        SensitiveWordDO entity = sensitiveWordMapper.selectById(request.getId());
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        BeanHelper.copyNonNullProperties(request, entity, "id");
        sensitiveWordMapper.updateById(entity);
        log.info("敏感词更新: id={}", request.getId());
    }

    @Override
    public void deleteById(Long id) {
        sensitiveWordMapper.deleteById(id);
        log.info("敏感词删除: id={}", id);
    }

    @Override
    public SensitiveWordVO getById(Long id) {
        SensitiveWordDO entity = sensitiveWordMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        return convertToVO(entity);
    }

    @Override
    public PageResponse<SensitiveWordVO> page(SensitiveWordPageRequest request) {
        Page<SensitiveWordDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<SensitiveWordDO> result = sensitiveWordMapper.selectPage(
                page,
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SensitiveWordDO>()
                        .eq(SensitiveWordDO::getIsDeleted, 0)
                        .like(request.getWord() != null && !request.getWord().isEmpty(),
                                SensitiveWordDO::getWord, request.getWord())
                        .eq(request.getCategory() != null && !request.getCategory().isEmpty(),
                                SensitiveWordDO::getCategory, request.getCategory())
                        .eq(request.getEnabled() != null, SensitiveWordDO::getEnabled, request.getEnabled())
                        .orderByDesc(SensitiveWordDO::getCreateTime));
        List<SensitiveWordVO> list = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), list);
    }

    @Override
    public List<SensitiveWordVO> listEnabled() {
        return sensitiveWordMapper.selectEnabled().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
    }

    private SensitiveWordVO convertToVO(SensitiveWordDO entity) {
        if (entity == null) {
            return null;
        }
        SensitiveWordVO vo = new SensitiveWordVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setCreateTime(DateUtil.toTimestamp(entity.getCreateTime()));
        vo.setUpdateTime(DateUtil.toTimestamp(entity.getUpdateTime()));
        return vo;
    }
}
