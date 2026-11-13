package ps.lylb.ai.guide.service.configcrud.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.dal.dataobject.RouteRuleDO;
import ps.lylb.ai.guide.dal.mapper.RouteRuleMapper;
import ps.lylb.ai.guide.model.enums.GradeEnum;
import ps.lylb.ai.guide.model.enums.RouteMatchTypeEnum;
import ps.lylb.ai.guide.model.request.admin.RouteRuleCreateRequest;
import ps.lylb.ai.guide.model.request.admin.RouteRulePageRequest;
import ps.lylb.ai.guide.model.request.admin.RouteRuleUpdateRequest;
import ps.lylb.ai.guide.model.response.RouteRuleVO;
import ps.lylb.ai.guide.util.BeanHelper;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.DateUtil;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.service.configcrud.RouteRuleService;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 分级路由规则服务实现
 */
@Slf4j
@Service
public class RouteRuleServiceImpl implements RouteRuleService {

    @Resource
    private RouteRuleMapper routeRuleMapper;

    @Override
    public Long create(RouteRuleCreateRequest request) {
        validateMatchType(request.getMatchType());
        validateGrade(request.getTargetGrade());
        RouteRuleDO entity = new RouteRuleDO();
        BeanHelper.copyNonNullProperties(request, entity);
        if (entity.getPriority() == null) {
            entity.setPriority(0);
        }
        if (entity.getEnabled() == null) {
            entity.setEnabled(1);
        }
        routeRuleMapper.insert(entity);
        log.info("分级规则创建: id={}, ruleName={}, matchType={}", entity.getId(), entity.getRuleName(), entity.getMatchType());
        return entity.getId();
    }

    @Override
    public void update(RouteRuleUpdateRequest request) {
        RouteRuleDO entity = routeRuleMapper.selectById(request.getId());
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        if (request.getMatchType() != null) {
            validateMatchType(request.getMatchType());
        }
        if (request.getTargetGrade() != null) {
            validateGrade(request.getTargetGrade());
        }
        BeanHelper.copyNonNullProperties(request, entity, "id");
        routeRuleMapper.updateById(entity);
        log.info("分级规则更新: id={}", request.getId());
    }

    @Override
    public void deleteById(Long id) {
        routeRuleMapper.deleteById(id);
        log.info("分级规则删除: id={}", id);
    }

    @Override
    public RouteRuleVO getById(Long id) {
        RouteRuleDO entity = routeRuleMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据不存在");
        }
        return convertToVO(entity);
    }

    @Override
    public PageResponse<RouteRuleVO> page(RouteRulePageRequest request) {
        Page<RouteRuleDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<RouteRuleDO> result = routeRuleMapper.selectPageByCondition(page, request);
        List<RouteRuleVO> list = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), list);
    }

    @Override
    public List<RouteRuleVO> listEnabled() {
        return routeRuleMapper.selectEnabledOrderByPriority().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
    }

    private void validateMatchType(String matchType) {
        boolean matched = false;
        for (RouteMatchTypeEnum type : RouteMatchTypeEnum.values()) {
            if (type.getCode().equalsIgnoreCase(matchType)) {
                matched = true;
                break;
            }
        }
        if (!matched) {
            throw new BusinessException("匹配类型非法: " + matchType);
        }
    }

    private void validateGrade(String grade) {
        GradeEnum.of(grade);
    }

    private RouteRuleVO convertToVO(RouteRuleDO entity) {
        if (entity == null) {
            return null;
        }
        RouteRuleVO vo = new RouteRuleVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setCreateTime(DateUtil.toTimestamp(entity.getCreateTime()));
        vo.setUpdateTime(DateUtil.toTimestamp(entity.getUpdateTime()));
        return vo;
    }
}
