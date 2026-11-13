package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.biz.eval.EvalCollectorService;
import ps.lylb.ai.guide.dal.dataobject.EvalCandidateDO;
import ps.lylb.ai.guide.dal.mapper.EvalCandidateMapper;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 线上采集接口：按策略从本地 trace 表（ews_ai_trace_log）采样入候选池；候选采纳/拒绝转评测用例
 * 采纳只写业务库主数据（ews_ai_eval_case），Langfuse 投影由 DatasetSync 完成（T2）
 */
@Slf4j
@RestController
@RequestMapping("/eval/collect")
public class EvalCollectorController {

    @Resource
    private EvalCollectorService evalCollectorService;

    @Resource
    private EvalCandidateMapper evalCandidateMapper;

    @Resource
    private ps.lylb.ai.guide.biz.eval.DatasetSyncService evalDatasetSyncService;

    /** 手动触发采集（策略可组合） */
    @PostMapping
    public Result<Map<String, Object>> collect(@RequestParam(defaultValue = "MANUAL") String trigger,
                                               @RequestParam(defaultValue = "10") int randomN,
                                               @RequestParam(defaultValue = "true") boolean degraded,
                                               @RequestParam(defaultValue = "true") boolean slow,
                                               @RequestParam(defaultValue = "true") boolean multiTurn,
                                               @RequestParam(defaultValue = "false") boolean negative) {
        Map<String, Object> result = evalCollectorService.collect(
                trigger, randomN, degraded, slow, multiTurn, negative, true);
        return Result.success(result);
    }

    /** 候选池列表 */
    @GetMapping("/candidates")
    public Result<java.util.List<EvalCandidateDO>> candidates(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<EvalCandidateDO> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, Math.min(Math.max(limit, 1), 500));
        List<EvalCandidateDO> list = evalCandidateMapper.selectPage(page,
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EvalCandidateDO>()
                        .eq(EvalCandidateDO::getIsDeleted, 0)
                        .eq(status != null && !status.isEmpty(), EvalCandidateDO::getStatus, status)
                        .orderByDesc(EvalCandidateDO::getCollectedAt))
                .getRecords();
        return Result.success(list);
    }

    /** 采纳候选 → 转正为评测用例（写业务库主数据，触发 DatasetSync 投影） */
    @PostMapping("/candidate/adopt")
    public Result<ps.lylb.ai.guide.model.dto.EvalCaseDTO> adopt(@RequestParam Long candidateId) {
        ps.lylb.ai.guide.model.dto.EvalCaseDTO dto = new ps.lylb.ai.guide.model.dto.EvalCaseDTO();
        ps.lylb.ai.guide.dal.dataobject.EvalCaseDO evalCase = evalCollectorService.adopt(candidateId);
        try {
            evalDatasetSyncService.syncOne(evalCase);
        } catch (Exception e) {
            log.warn("采纳投影失败(仅告警，每日兜底同步会补): {}", e.getMessage());
        }
        dto.setId(evalCase.getId());
        dto.setCaseNo(evalCase.getCaseNo());
        dto.setQuestion(evalCase.getQuestion());
        return Result.success(dto);
    }

    /** 拒绝候选 */
    @PostMapping("/candidate/reject")
    public Result<Void> reject(@RequestParam Long candidateId) {
        evalCollectorService.reject(candidateId);
        return Result.success();
    }
}
