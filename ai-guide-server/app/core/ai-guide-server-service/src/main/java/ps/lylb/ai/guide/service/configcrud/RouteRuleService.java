package ps.lylb.ai.guide.service.configcrud;

import ps.lylb.ai.guide.model.request.admin.RouteRuleCreateRequest;
import ps.lylb.ai.guide.model.request.admin.RouteRulePageRequest;
import ps.lylb.ai.guide.model.request.admin.RouteRuleUpdateRequest;
import ps.lylb.ai.guide.model.response.RouteRuleVO;
import ps.lylb.ai.guide.util.PageResponse;

import java.util.List;

/**
 * 分级路由规则服务（变更分级 L1：热生效）
 */
public interface RouteRuleService {

    Long create(RouteRuleCreateRequest request);

    void update(RouteRuleUpdateRequest request);

    void deleteById(Long id);

    RouteRuleVO getById(Long id);

    PageResponse<RouteRuleVO> page(RouteRulePageRequest request);

    /**
     * 全量启用规则（规则缓存加载用，priority 降序）
     */
    List<RouteRuleVO> listEnabled();
}
