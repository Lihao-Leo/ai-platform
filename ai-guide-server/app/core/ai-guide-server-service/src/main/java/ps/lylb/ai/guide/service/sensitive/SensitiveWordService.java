package ps.lylb.ai.guide.service.sensitive;

import ps.lylb.ai.guide.model.request.admin.SensitiveWordCreateRequest;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordPageRequest;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordUpdateRequest;
import ps.lylb.ai.guide.model.response.SensitiveWordVO;
import ps.lylb.ai.guide.util.PageResponse;

import java.util.List;

/**
 * 敏感词配置服务（变更分级 L1：运营自助，热生效）
 */
public interface SensitiveWordService {

    Long create(SensitiveWordCreateRequest request);

    void update(SensitiveWordUpdateRequest request);

    void deleteById(Long id);

    SensitiveWordVO getById(Long id);

    PageResponse<SensitiveWordVO> page(SensitiveWordPageRequest request);

    /**
     * 全量启用词表（规则缓存加载用）
     */
    List<SensitiveWordVO> listEnabled();
}
