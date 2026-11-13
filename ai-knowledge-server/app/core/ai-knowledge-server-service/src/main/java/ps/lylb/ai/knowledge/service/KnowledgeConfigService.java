package ps.lylb.ai.knowledge.service;

import ps.lylb.ai.knowledge.model.request.KnowledgeConfigCreateRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigPageRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigUpdateRequest;
import ps.lylb.ai.knowledge.model.vo.KnowledgeConfigVO;
import ps.lylb.ai.knowledge.util.PageResponse;

import java.util.List;

/**
 * 知识库配置 Service 接口
 */
public interface KnowledgeConfigService {

    /** 创建知识库配置 */
    Long create(KnowledgeConfigCreateRequest request);

    /** 更新知识库配置 */
    void update(KnowledgeConfigUpdateRequest request);

    /** 根据ID查询 */
    KnowledgeConfigVO getById(Long id);

    /** 分页查询 */
    PageResponse<KnowledgeConfigVO> page(KnowledgeConfigPageRequest request);

    /** 删除（逻辑删除） */
    void deleteById(Long id);

    /** 查询所有启用同步的配置 */
    List<KnowledgeConfigVO> listEnabled();

    /** 更新datasetId */
    void updateDatasetId(Long configId, String datasetId);

    /** 回写上次成功同步行数（质量门禁波动对比基准） */
    void updateLastRowCount(Long configId, int rowCount);
}
