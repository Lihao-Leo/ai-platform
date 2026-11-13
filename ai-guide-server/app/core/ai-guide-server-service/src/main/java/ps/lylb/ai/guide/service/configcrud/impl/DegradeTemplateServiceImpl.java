package ps.lylb.ai.guide.service.configcrud.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.dal.dataobject.DegradeTemplateDO;
import ps.lylb.ai.guide.dal.mapper.DegradeTemplateMapper;
import ps.lylb.ai.guide.model.enums.TemplateSceneEnum;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplateCreateRequest;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplatePageRequest;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplateUpdateRequest;
import ps.lylb.ai.guide.model.response.DegradeTemplateVO;
import ps.lylb.ai.guide.util.BeanHelper;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.DateUtil;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.service.configcrud.DegradeTemplateService;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 降级话术模板服务实现
 */
@Slf4j
@Service
public class DegradeTemplateServiceImpl implements DegradeTemplateService {

    @Resource
    private DegradeTemplateMapper degradeTemplateMapper;

    @Override
    public Long create(DegradeTemplateCreateRequest request) {
        validateScene(request.getScene());
        DegradeTemplateDO entity = new DegradeTemplateDO();
        BeanHelper.copyNonNullProperties(request, entity);
        if (entity.getLocked() == null) {
            entity.setLocked(0);
        }
        if (entity.getEnabled() == null) {
            entity.setEnabled(1);
        }
        degradeTemplateMapper.insert(entity);
        log.info("降级模板创建: id={}, templateCode={}, scene={}", entity.getId(), entity.getTemplateCode(), entity.getScene());
        return entity.getId();
    }

    @Override
    public void update(DegradeTemplateUpdateRequest request) {
        DegradeTemplateDO entity = degradeTemplateMapper.selectById(request.getId());
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        if (entity.getLocked() != null && entity.getLocked() == 1) {
            throw new BusinessException("锁定段模板不可修改（facts 注入内容，运营不可删改）");
        }
        if (request.getScene() != null) {
            validateScene(request.getScene());
        }
        BeanHelper.copyNonNullProperties(request, entity, "id", "templateCode", "locked");
        degradeTemplateMapper.updateById(entity);
        log.info("降级模板更新: id={}", request.getId());
    }

    @Override
    public void deleteById(Long id) {
        DegradeTemplateDO entity = degradeTemplateMapper.selectById(id);
        if (entity != null && entity.getLocked() != null && entity.getLocked() == 1) {
            throw new BusinessException("锁定段模板不可删除（facts 注入内容，运营不可删改）");
        }
        degradeTemplateMapper.deleteById(id);
        log.info("降级模板删除: id={}", id);
    }

    @Override
    public DegradeTemplateVO getById(Long id) {
        DegradeTemplateDO entity = degradeTemplateMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        return convertToVO(entity);
    }

    @Override
    public PageResponse<DegradeTemplateVO> page(DegradeTemplatePageRequest request) {
        Page<DegradeTemplateDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<DegradeTemplateDO> result = degradeTemplateMapper.selectPageByCondition(page, request);
        List<DegradeTemplateVO> list = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), list);
    }

    @Override
    public List<DegradeTemplateVO> listEnabled() {
        return degradeTemplateMapper.selectEnabled().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
    }

    private void validateScene(String scene) {
        boolean matched = false;
        for (TemplateSceneEnum sceneEnum : TemplateSceneEnum.values()) {
            if (sceneEnum.getCode().equals(scene)) {
                matched = true;
                break;
            }
        }
        if (!matched) {
            throw new BusinessException("使用场景非法: " + scene);
        }
    }

    private DegradeTemplateVO convertToVO(DegradeTemplateDO entity) {
        if (entity == null) {
            return null;
        }
        DegradeTemplateVO vo = new DegradeTemplateVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setCreateTime(DateUtil.toTimestamp(entity.getCreateTime()));
        vo.setUpdateTime(DateUtil.toTimestamp(entity.getUpdateTime()));
        return vo;
    }
}
