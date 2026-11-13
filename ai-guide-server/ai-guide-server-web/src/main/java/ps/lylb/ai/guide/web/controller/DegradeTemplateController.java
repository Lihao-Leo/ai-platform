package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplateCreateRequest;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplatePageRequest;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplateUpdateRequest;
import ps.lylb.ai.guide.model.response.DegradeTemplateVO;
import ps.lylb.ai.guide.service.configcrud.DegradeTemplateService;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 降级话术模板管理（锁定段不可删改）
 */
@Slf4j
@RestController
@RequestMapping("/degrade-template")
public class DegradeTemplateController {

    @Resource
    private DegradeTemplateService degradeTemplateService;

    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid DegradeTemplateCreateRequest request) {
        return Result.success(degradeTemplateService.create(request));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid DegradeTemplateUpdateRequest request) {
        degradeTemplateService.update(request);
        return Result.success();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        degradeTemplateService.deleteById(id);
        return Result.success();
    }

    @GetMapping("/get")
    public Result<DegradeTemplateVO> getById(@RequestParam Long id) {
        return Result.success(degradeTemplateService.getById(id));
    }

    @PostMapping("/page")
    public Result<PageResponse<DegradeTemplateVO>> page(DegradeTemplatePageRequest request) {
        return Result.success(degradeTemplateService.page(request));
    }
}
