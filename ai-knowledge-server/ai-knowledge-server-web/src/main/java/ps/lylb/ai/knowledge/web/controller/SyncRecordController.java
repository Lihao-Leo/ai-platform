package ps.lylb.ai.knowledge.web.controller;

import org.springframework.web.bind.annotation.*;
import ps.lylb.ai.knowledge.biz.KnowledgeSyncBiz;
import ps.lylb.ai.knowledge.biz.SyncRecordBiz;
import ps.lylb.ai.knowledge.model.request.SyncRecordPageRequest;
import ps.lylb.ai.knowledge.model.vo.SyncRecordVO;
import ps.lylb.ai.knowledge.util.PageResponse;
import ps.lylb.ai.knowledge.util.Result;

import javax.annotation.Resource;
import java.util.Map;

/**
 * 同步记录 Controller
 */
@RestController
@RequestMapping("/sync-record")
public class SyncRecordController {

    @Resource
    private SyncRecordBiz syncRecordBiz;

    @Resource
    private KnowledgeSyncBiz knowledgeSyncBiz;

    /** 手动触发全量同步 */
    @PostMapping("/sync")
    public Result<String> triggerSync() {
        knowledgeSyncBiz.executeFullSync();
        return Result.success("同步任务已触发");
    }

    /** 分页查询同步记录 */
    @GetMapping("/page")
    public Result<PageResponse<SyncRecordVO>> page(SyncRecordPageRequest request) {
        return Result.success(syncRecordBiz.page(request));
    }

    /** 根据ID查询同步记录 */
    @GetMapping("/get")
    public Result<SyncRecordVO> getById(@RequestParam Long id) {
        return Result.success(syncRecordBiz.getById(id));
    }

    /** 按知识库ID清理：清空 Dify 文档 + 文档映射 + 同步记录(含失败明细)，返回各步删除数量 */
    @DeleteMapping("/dataset/{datasetId}")
    public Result<Map<String, Object>> resetDataset(@PathVariable("datasetId") String datasetId) {
        return Result.success(knowledgeSyncBiz.resetDataset(datasetId));
    }
}
