package ps.lylb.ai.guide.service.configcrud.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.dal.dataobject.IntentConfigDO;
import ps.lylb.ai.guide.dal.mapper.IntentConfigMapper;
import ps.lylb.ai.guide.model.enums.GradeEnum;
import ps.lylb.ai.guide.model.request.admin.IntentConfigCreateRequest;
import ps.lylb.ai.guide.model.request.admin.IntentConfigPageRequest;
import ps.lylb.ai.guide.model.request.admin.IntentConfigUpdateRequest;
import ps.lylb.ai.guide.model.response.IntentConfigVO;
import ps.lylb.ai.guide.util.BeanHelper;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.DateUtil;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.service.configcrud.IntentConfigService;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 意图配置服务实现
 */
@Slf4j
@Service
public class IntentConfigServiceImpl implements IntentConfigService {

    @Resource
    private IntentConfigMapper intentConfigMapper;

    @Override
    public Long create(IntentConfigCreateRequest request) {
        IntentConfigDO entity = new IntentConfigDO();
        BeanHelper.copyNonNullProperties(request, entity);
        if (entity.getPriority() == null) {
            entity.setPriority(0);
        }
        if (entity.getEnabled() == null) {
            entity.setEnabled(1);
        }
        if (entity.getSearchRequired() == null) {
            entity.setSearchRequired(0);
        }
        if (entity.getVerifyRequired() == null) {
            entity.setVerifyRequired(0);
        }
        validateGrade(entity.getDefaultGrade());
        intentConfigMapper.insert(entity);
        log.info("意图配置创建: id={}, intentCode={}", entity.getId(), entity.getIntentCode());
        return entity.getId();
    }

    @Override
    public void update(IntentConfigUpdateRequest request) {
        IntentConfigDO entity = intentConfigMapper.selectById(request.getId());
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        if (request.getDefaultGrade() != null) {
            validateGrade(request.getDefaultGrade());
        }
        BeanHelper.copyNonNullProperties(request, entity, "id", "intentCode");
        intentConfigMapper.updateById(entity);
        log.info("意图配置更新: id={}", request.getId());
    }

    @Override
    public void deleteById(Long id) {
        intentConfigMapper.deleteById(id);
        log.info("意图配置删除: id={}", id);
    }

    @Override
    public IntentConfigVO getById(Long id) {
        IntentConfigDO entity = intentConfigMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        return convertToVO(entity);
    }

    @Override
    public PageResponse<IntentConfigVO> page(IntentConfigPageRequest request) {
        Page<IntentConfigDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<IntentConfigDO> result = intentConfigMapper.selectPageByCondition(page, request);
        List<IntentConfigVO> list = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), list);
    }

    @Override
    public List<IntentConfigVO> listEnabled() {
        return intentConfigMapper.selectEnabled().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
    }

    private void validateGrade(String grade) {
        GradeEnum.of(grade);
    }

    private IntentConfigVO convertToVO(IntentConfigDO entity) {
        if (entity == null) {
            return null;
        }
        IntentConfigVO vo = new IntentConfigVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setCreateTime(DateUtil.toTimestamp(entity.getCreateTime()));
        vo.setUpdateTime(DateUtil.toTimestamp(entity.getUpdateTime()));
        return vo;
    }
}
