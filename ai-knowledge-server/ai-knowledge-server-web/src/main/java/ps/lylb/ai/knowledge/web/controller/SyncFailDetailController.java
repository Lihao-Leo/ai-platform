package ps.lylb.ai.knowledge.web.controller;

import org.springframework.web.bind.annotation.*;
import ps.lylb.ai.knowledge.biz.SyncFailDetailBiz;
import ps.lylb.ai.knowledge.model.request.SyncFailDetailPageRequest;
import ps.lylb.ai.knowledge.model.vo.SyncFailDetailVO;
import ps.lylb.ai.knowledge.util.PageResponse;
import ps.lylb.ai.knowledge.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 同步失败明细 Controller
 */
@RestController
@RequestMapping("/sync-fail")
public class SyncFailDetailController {

    @Resource
    private SyncFailDetailBiz syncFailDetailBiz;

    /** 分页查询失败明细 */
    @GetMapping("/page")
    public Result<PageResponse<SyncFailDetailVO>> page(@Valid SyncFailDetailPageRequest request) {
        return Result.success(syncFailDetailBiz.page(request));
    }
}
