package ps.lylb.ai.guide.service.configcrud;

import ps.lylb.ai.guide.model.request.admin.DegradeTemplateCreateRequest;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplatePageRequest;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplateUpdateRequest;
import ps.lylb.ai.guide.model.response.DegradeTemplateVO;
import ps.lylb.ai.guide.util.PageResponse;

import java.util.List;

/**
 * 降级话术模板服务
 */
public interface DegradeTemplateService {

    Long create(DegradeTemplateCreateRequest request);

    void update(DegradeTemplateUpdateRequest request);

    void deleteById(Long id);

    DegradeTemplateVO getById(Long id);

    PageResponse<DegradeTemplateVO> page(DegradeTemplatePageRequest request);

    /**
     * 全量启用模板（规则缓存加载用）
     */
    List<DegradeTemplateVO> listEnabled();
}
