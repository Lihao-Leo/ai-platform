package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.biz.eval.EvalRunnerService;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;

/**
 * 评测接口：跑评测批次 / 查看报告
 */
@Slf4j
@RestController
@RequestMapping("/eval")
public class EvalController {

    @Resource
    private EvalRunnerService evalRunnerService;

    /** 执行一轮评测（limit 控制用例数，0=全部启用用例；runName 为实验标识，Run 对比 key） */
    @PostMapping("/run")
    public Result<Map<String, Object>> run(@RequestParam(defaultValue = "0") int limit,
                                           @RequestParam(required = false) String runName) {
        EvalRunnerService.Report report = evalRunnerService.run(limit, runName);
        Map<String, Object> data = new HashMap<>();
        data.put("batchId", report.getBatchId());
        data.put("total", report.getTotal());
        data.put("summary", report.getSummary());
        return Result.success(data);
    }

    /** 评测集投影同步（业务库 → Langfuse Dataset，幂等，DB 为准） */
    @PostMapping("/sync")
    public Result<Map<String, Object>> sync() {
        return Result.success(evalDatasetSyncService.syncAll());
    }

    /** 回归门禁：对比 candidate 与 baseline 批次的分维度指标 */
    @PostMapping("/regression")
    public Result<Map<String, Object>> regression(@RequestParam String candidate,
                                                  @RequestParam String baseline) {
        return Result.success(evalGateService.regression(candidate, baseline));
    }

    /** 评测批次明细 */
    @GetMapping("/report")
    public Result<Map<String, Object>> report(@RequestParam String batchId) {
        java.util.List<ps.lylb.ai.guide.dal.dataobject.EvalResultDO> rows =
                evalResultMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ps.lylb.ai.guide.dal.dataobject.EvalResultDO>()
                                .eq(ps.lylb.ai.guide.dal.dataobject.EvalResultDO::getBatchId, batchId)
                                .orderByDesc(ps.lylb.ai.guide.dal.dataobject.EvalResultDO::getIntentHit));
        long intentHits = rows.stream().filter(r -> r.getIntentHit() == 1).count();
        long recallHits = rows.stream().filter(r -> r.getRecallHit() == 1).count();
        Map<String, Object> data = new HashMap<>();
        data.put("batchId", batchId);
        data.put("total", rows.size());
        data.put("intentAccuracy", rows.isEmpty() ? "0%" : Math.round(intentHits * 10000.0 / rows.size()) / 100.0 + "%");
        data.put("recallRate", rows.isEmpty() ? "0%" : Math.round(recallHits * 10000.0 / rows.size()) / 100.0 + "%");
        data.put("details", rows);
        return Result.success(data);
    }

    @Resource
    private ps.lylb.ai.guide.dal.mapper.EvalResultMapper evalResultMapper;

    @Resource
    private ps.lylb.ai.guide.biz.eval.DatasetSyncService evalDatasetSyncService;

    @Resource
    private ps.lylb.ai.guide.biz.eval.EvalGateService evalGateService;
}
