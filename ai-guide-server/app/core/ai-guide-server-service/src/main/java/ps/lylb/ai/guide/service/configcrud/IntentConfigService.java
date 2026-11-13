package ps.lylb.ai.guide.service.configcrud;

import ps.lylb.ai.guide.model.request.admin.IntentConfigCreateRequest;
import ps.lylb.ai.guide.model.request.admin.IntentConfigPageRequest;
import ps.lylb.ai.guide.model.request.admin.IntentConfigUpdateRequest;
import ps.lylb.ai.guide.model.response.IntentConfigVO;
import ps.lylb.ai.guide.util.PageResponse;

import java.util.List;

/**
 * 意图配置服务（变更分级 L1：运营自助，热生效）
 */
public interface IntentConfigService {

    Long create(IntentConfigCreateRequest request);

    void update(IntentConfigUpdateRequest request);

    void deleteById(Long id);

    IntentConfigVO getById(Long id);

    PageResponse<IntentConfigVO> page(IntentConfigPageRequest request);

    /**
     * 全量启用配置（规则缓存加载用，priority 降序）
     */
    List<IntentConfigVO> listEnabled();
}
