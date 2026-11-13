package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.admin.IntentConfigCreateRequest;
import ps.lylb.ai.guide.model.request.admin.IntentConfigPageRequest;
import ps.lylb.ai.guide.model.request.admin.IntentConfigUpdateRequest;
import ps.lylb.ai.guide.model.response.IntentConfigVO;
import ps.lylb.ai.guide.service.configcrud.IntentConfigService;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 意图配置管理（变更分级 L1：运营自助，热生效）
 */
@Slf4j
@RestController
@RequestMapping("/intent")
public class IntentConfigController {

    @Resource
    private IntentConfigService intentConfigService;

    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid IntentConfigCreateRequest request) {
        return Result.success(intentConfigService.create(request));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid IntentConfigUpdateRequest request) {
        intentConfigService.update(request);
        return Result.success();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        intentConfigService.deleteById(id);
        return Result.success();
    }

    @GetMapping("/get")
    public Result<IntentConfigVO> getById(@RequestParam Long id) {
        return Result.success(intentConfigService.getById(id));
    }

    @PostMapping("/page")
    public Result<PageResponse<IntentConfigVO>> page(IntentConfigPageRequest request) {
        return Result.success(intentConfigService.page(request));
    }
}
