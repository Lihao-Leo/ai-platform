package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.guide.dal.dataobject.RouteRuleDO;
import ps.lylb.ai.guide.model.request.admin.RouteRulePageRequest;

import java.util.List;

@Mapper
public interface RouteRuleMapper extends BaseMapper<RouteRuleDO> {

    /**
     * 查询全部启用的分级规则（按优先级降序，first-match-wins）
     */
    List<RouteRuleDO> selectEnabledOrderByPriority();

    /**
     * 分页查询（名称模糊、匹配类型、启用过滤）
     */
    IPage<RouteRuleDO> selectPageByCondition(Page<RouteRuleDO> page,
                                             @Param("request") RouteRulePageRequest request);
}
