package ps.lylb.ai.gateway.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import ps.lylb.ai.gateway.model.Result;
import ps.lylb.ai.gateway.model.request.ApiKeyCreateRequest;
import ps.lylb.ai.gateway.model.request.ApiKeyPageQueryRequest;
import ps.lylb.ai.gateway.model.request.ApiKeyUpdateRequest;
import ps.lylb.ai.gateway.model.response.ApiKeyConfigResponse;
import ps.lylb.ai.gateway.model.response.GatewayPageResponse;
import ps.lylb.ai.gateway.service.ApiKeyConfigService;
import reactor.core.publisher.Mono;

import javax.annotation.Resource;

/**
 * API Key 配置管理接口（内部接口，不走鉴权和限流）
 */
@Slf4j
@RestController
@RequestMapping("/admin/apikey")
public class ApiKeyConfigController {

    @Resource
    private ApiKeyConfigService apiKeyConfigService;

    @PostMapping("/create")
    public Mono<Result<ApiKeyConfigResponse>> create(@RequestBody ApiKeyCreateRequest request) {
        return apiKeyConfigService.create(request)
                .map(Result::success)
                .onErrorResume(e -> Mono.just(Result.fail(400, e.getMessage())));
    }

    @PostMapping("/update")
    public Mono<Result<ApiKeyConfigResponse>> update(@RequestBody ApiKeyUpdateRequest request) {
        return apiKeyConfigService.update(request)
                .map(Result::success)
                .onErrorResume(e -> Mono.just(Result.fail(400, e.getMessage())));
    }

    @PostMapping("/delete/{id}")
    public Mono<Result<String>> deleteById(@PathVariable Long id) {
        return apiKeyConfigService.deleteById(id)
                .thenReturn(Result.success("删除成功"))
                .onErrorResume(e -> Mono.just(Result.fail(400, e.getMessage())));
    }

    @GetMapping("/{id}")
    public Mono<Result<ApiKeyConfigResponse>> getById(@PathVariable Long id) {
        return apiKeyConfigService.getById(id)
                .map(Result::success)
                .defaultIfEmpty(Result.fail(404, "记录不存在"));
    }

    @PostMapping("/page")
    public Mono<Result<GatewayPageResponse<ApiKeyConfigResponse>>> page(@RequestBody ApiKeyPageQueryRequest request) {
        return apiKeyConfigService.page(request)
                .map(Result::success);
    }
}
