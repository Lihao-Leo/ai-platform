package ps.lylb.ai.knowledge.service;

import ps.lylb.ai.knowledge.model.request.SyncFailDetailPageRequest;
import ps.lylb.ai.knowledge.model.request.SyncRecordPageRequest;
import ps.lylb.ai.knowledge.model.vo.SyncFailDetailVO;
import ps.lylb.ai.knowledge.model.vo.SyncRecordVO;
import ps.lylb.ai.knowledge.util.PageResponse;

/**
 * 同步记录 Service 接口
 */
public interface SyncRecordService {

    /** 查询正在运行的同步记录 */
    SyncRecordVO getRunningByDatasetId(String datasetId);

    /** 创建同步记录，返回ID */
    Long createRecord(String datasetId, String datasetName);

    /** 更新为成功 */
    void updateSuccess(Long recordId, int totalCount, int insertCount, int updateCount,
                       int skipCount, int deleteCount, int failCount, long costMs);

    /** 更新为成功（含 chunk 级计数，批次 diff 报告） */
    void updateSuccessWithChunk(Long recordId, int totalCount, int insertCount, int updateCount,
                                int skipCount, int deleteCount, int failCount,
                                int chunkInsertCount, int chunkUpdateCount, int chunkDeleteCount,
                                long costMs);

    /** 更新为失败 */
    void updateFailed(Long recordId, String remark, int totalCount, int failCount, long costMs);

    /** 分页查询 */
    PageResponse<SyncRecordVO> page(SyncRecordPageRequest request);

    /** 根据ID查询 */
    SyncRecordVO getById(Long id);

    /** 分页查询失败明细 */
    PageResponse<SyncFailDetailVO> pageFailDetail(SyncFailDetailPageRequest request);

    /** 按知识库ID删除所有同步记录及其失败明细（软删），返回删除记录数 */
    int deleteByDatasetId(String datasetId);
}
