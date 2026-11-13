package ps.lylb.ai.knowledge.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.dal.dataobject.SyncFailDetailDO;
import ps.lylb.ai.knowledge.dal.dataobject.SyncRecordDO;
import ps.lylb.ai.knowledge.dal.mapper.SyncFailDetailMapper;
import ps.lylb.ai.knowledge.dal.mapper.SyncRecordMapper;
import ps.lylb.ai.knowledge.model.enums.SyncStatus;
import ps.lylb.ai.knowledge.model.request.SyncFailDetailPageRequest;
import ps.lylb.ai.knowledge.model.request.SyncRecordPageRequest;
import ps.lylb.ai.knowledge.model.vo.SyncFailDetailVO;
import ps.lylb.ai.knowledge.model.vo.SyncRecordVO;
import ps.lylb.ai.knowledge.service.SyncRecordService;
import ps.lylb.ai.knowledge.util.BusinessException;
import ps.lylb.ai.knowledge.util.PageResponse;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class SyncRecordServiceImpl implements SyncRecordService {

    @Resource
    private SyncRecordMapper syncRecordMapper;

    @Resource
    private SyncFailDetailMapper syncFailDetailMapper;

    @Override
    public SyncRecordVO getRunningByDatasetId(String datasetId) {
        SyncRecordDO record = syncRecordMapper.selectRunningByDatasetId(datasetId);
        return convertToVO(record);
    }

    @Override
    public Long createRecord(String datasetId, String datasetName) {
        SyncRecordDO record = new SyncRecordDO();
        record.setSyncDate(LocalDate.now());
        record.setDatasetId(datasetId);
        record.setDatasetName(datasetName);
        record.setStatus(SyncStatus.RUNNING);
        record.setTotalCount(0);
        record.setInsertCount(0);
        record.setUpdateCount(0);
        record.setSkipCount(0);
        record.setDeleteCount(0);
        record.setFailCount(0);
        record.setCostMs(0L);
        syncRecordMapper.insert(record);
        return record.getId();
    }

    @Override
    public void updateSuccess(Long recordId, int totalCount, int insertCount, int updateCount,
                              int skipCount, int deleteCount, int failCount, long costMs) {
        SyncRecordDO record = syncRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException("同步记录不存在");
        }
        record.setStatus(SyncStatus.SUCCESS);
        record.setTotalCount(totalCount);
        record.setInsertCount(insertCount);
        record.setUpdateCount(updateCount);
        record.setSkipCount(skipCount);
        record.setDeleteCount(deleteCount);
        record.setFailCount(failCount);
        record.setCostMs(costMs);
        syncRecordMapper.updateById(record);
    }

    @Override
    public void updateSuccessWithChunk(Long recordId, int totalCount, int insertCount, int updateCount,
                                       int skipCount, int deleteCount, int failCount,
                                       int chunkInsertCount, int chunkUpdateCount, int chunkDeleteCount,
                                       long costMs) {
        SyncRecordDO record = syncRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException("同步记录不存在");
        }
        record.setStatus(SyncStatus.SUCCESS);
        record.setTotalCount(totalCount);
        record.setInsertCount(insertCount);
        record.setUpdateCount(updateCount);
        record.setSkipCount(skipCount);
        record.setDeleteCount(deleteCount);
        record.setFailCount(failCount);
        record.setChunkInsertCount(chunkInsertCount);
        record.setChunkUpdateCount(chunkUpdateCount);
        record.setChunkDeleteCount(chunkDeleteCount);
        record.setCostMs(costMs);
        syncRecordMapper.updateById(record);
    }

    @Override
    public void updateFailed(Long recordId, String remark, int totalCount, int failCount, long costMs) {
        SyncRecordDO record = syncRecordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException("同步记录不存在");
        }
        record.setStatus(SyncStatus.FAILED);
        record.setRemark(remark);
        record.setTotalCount(totalCount);
        record.setFailCount(failCount);
        record.setCostMs(costMs);
        syncRecordMapper.updateById(record);
    }

    @Override
    public PageResponse<SyncRecordVO> page(SyncRecordPageRequest request) {
        Page<SyncRecordDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<SyncRecordDO> result = syncRecordMapper.selectPageByCondition(
                page, request.getDatasetName(), request.getStatus());
        List<SyncRecordVO> voList = result.getRecords().stream()
                .map(this::convertToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), voList);
    }

    @Override
    public SyncRecordVO getById(Long id) {
        SyncRecordDO record = syncRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException("同步记录不存在");
        }
        return convertToVO(record);
    }

    @Override
    public PageResponse<SyncFailDetailVO> pageFailDetail(SyncFailDetailPageRequest request) {
        Page<SyncFailDetailDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<SyncFailDetailDO> result = syncFailDetailMapper.selectPageByRecordId(page, request.getRecordId());
        List<SyncFailDetailVO> voList = result.getRecords().stream()
                .map(this::convertFailDetailToVO)
                .collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), voList);
    }

    @Override
    public int deleteByDatasetId(String datasetId) {
        // 先物理删除失败明细（子查询按 record_id 关联该 dataset 的记录），再物理删除同步记录
        syncFailDetailMapper.hardDeleteByDatasetId(datasetId);
        return syncRecordMapper.hardDeleteByDatasetId(datasetId);
    }

    private SyncRecordVO convertToVO(SyncRecordDO record) {
        if (record == null) {
            return null;
        }
        SyncRecordVO vo = new SyncRecordVO();
        BeanUtils.copyProperties(record, vo);
        return vo;
    }

    private SyncFailDetailVO convertFailDetailToVO(SyncFailDetailDO detail) {
        if (detail == null) {
            return null;
        }
        SyncFailDetailVO vo = new SyncFailDetailVO();
        BeanUtils.copyProperties(detail, vo);
        return vo;
    }
}
