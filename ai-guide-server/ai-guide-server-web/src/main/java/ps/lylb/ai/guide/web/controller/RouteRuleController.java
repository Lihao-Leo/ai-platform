package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.admin.RouteRuleCreateRequest;
import ps.lylb.ai.guide.model.request.admin.RouteRulePageRequest;
import ps.lylb.ai.guide.model.request.admin.RouteRuleUpdateRequest;
import ps.lylb.ai.guide.model.response.RouteRuleVO;
import ps.lylb.ai.guide.service.configcrud.RouteRuleService;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 分级路由规则管理（热生效：变更后 POST /ops/rule/refresh）
 */
@Slf4j
@RestController
@RequestMapping("/route-rule")
public class RouteRuleController {

    @Resource
    private RouteRuleService routeRuleService;

    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid RouteRuleCreateRequest request) {
        return Result.success(routeRuleService.create(request));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid RouteRuleUpdateRequest request) {
        routeRuleService.update(request);
        return Result.success();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        routeRuleService.deleteById(id);
        return Result.success();
    }

    @GetMapping("/get")
    public Result<RouteRuleVO> getById(@RequestParam Long id) {
        return Result.success(routeRuleService.getById(id));
    }

    @PostMapping("/page")
    public Result<PageResponse<RouteRuleVO>> page(RouteRulePageRequest request) {
        return Result.success(routeRuleService.page(request));
    }
}
