package ps.lylb.ai.knowledge.biz;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.model.request.SyncRecordPageRequest;
import ps.lylb.ai.knowledge.model.vo.SyncRecordVO;
import ps.lylb.ai.knowledge.service.SyncRecordService;
import ps.lylb.ai.knowledge.util.PageResponse;

import javax.annotation.Resource;

/**
 * 同步记录 业务编排
 */
@Slf4j
@Service
public class SyncRecordBiz {

    @Resource
    private SyncRecordService syncRecordService;

    public PageResponse<SyncRecordVO> page(SyncRecordPageRequest request) {
        return syncRecordService.page(request);
    }

    public SyncRecordVO getById(Long id) {
        return syncRecordService.getById(id);
    }
}
