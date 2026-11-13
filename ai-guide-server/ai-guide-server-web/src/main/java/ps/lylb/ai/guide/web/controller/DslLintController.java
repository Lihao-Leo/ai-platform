package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.admin.DslLintRequest;
import ps.lylb.ai.guide.model.response.DslLintResponse;
import ps.lylb.ai.guide.service.dslint.DslLintService;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * Dify DSL 静态检查（R5 发布门禁：LLM=1、检索=0、HTTP=0、节点≤6，超限拒绝发布）
 */
@Slf4j
@RestController
@RequestMapping("/dify-dsl")
public class DslLintController {

    @Resource
    private DslLintService dslLintService;

    @PostMapping("/lint")
    public Result<DslLintResponse> lint(@RequestBody @Valid DslLintRequest request) {
        return Result.success(dslLintService.lint(request));
    }
}
