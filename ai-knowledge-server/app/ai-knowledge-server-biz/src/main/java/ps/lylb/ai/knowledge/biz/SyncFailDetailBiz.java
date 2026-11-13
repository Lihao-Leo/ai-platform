package ps.lylb.ai.knowledge.biz;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.knowledge.model.request.SyncFailDetailPageRequest;
import ps.lylb.ai.knowledge.model.vo.SyncFailDetailVO;
import ps.lylb.ai.knowledge.service.SyncRecordService;
import ps.lylb.ai.knowledge.util.PageResponse;

import javax.annotation.Resource;

/**
 * 同步失败明细 业务编排
 */
@Slf4j
@Service
public class SyncFailDetailBiz {

    @Resource
    private SyncRecordService syncRecordService;

    public PageResponse<SyncFailDetailVO> page(SyncFailDetailPageRequest request) {
        return syncRecordService.pageFailDetail(request);
    }
}
