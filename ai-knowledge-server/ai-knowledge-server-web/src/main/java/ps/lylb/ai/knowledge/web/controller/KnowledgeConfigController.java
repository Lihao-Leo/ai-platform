package ps.lylb.ai.knowledge.web.controller;

import org.springframework.web.bind.annotation.*;
import ps.lylb.ai.knowledge.biz.KnowledgeConfigBiz;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigCreateRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigPageRequest;
import ps.lylb.ai.knowledge.model.request.KnowledgeConfigUpdateRequest;
import ps.lylb.ai.knowledge.model.vo.KnowledgeConfigVO;
import ps.lylb.ai.knowledge.util.PageResponse;
import ps.lylb.ai.knowledge.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 知识库配置管理 Controller
 */
@RestController
@RequestMapping("/config")
public class KnowledgeConfigController {

    @Resource
    private KnowledgeConfigBiz knowledgeConfigBiz;

    /** 创建知识库配置 */
    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid KnowledgeConfigCreateRequest request) {
        return Result.success(knowledgeConfigBiz.createConfig(request));
    }

    /** 更新知识库配置 */
    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid KnowledgeConfigUpdateRequest request) {
        knowledgeConfigBiz.updateConfig(request);
        return Result.success();
    }

    /** 根据ID查询 */
    @GetMapping("/get")
    public Result<KnowledgeConfigVO> getById(@RequestParam Long id) {
        return Result.success(knowledgeConfigBiz.getConfig(id));
    }

    /** 分页查询 */
    @GetMapping("/page")
    public Result<PageResponse<KnowledgeConfigVO>> page(KnowledgeConfigPageRequest request) {
        return Result.success(knowledgeConfigBiz.pageConfig(request));
    }

    /** 删除（逻辑删除） */
    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        knowledgeConfigBiz.deleteConfig(id);
        return Result.success();
    }
}
