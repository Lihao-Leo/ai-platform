package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.VerifyRequest;
import ps.lylb.ai.guide.model.response.VerifyResponse;
import ps.lylb.ai.guide.service.verify.FactsVerifyService;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 事实核验接口（L3.5 对内/联调）
 * POST /v1/facts/verify：一次调用 ≥20 个 ID，超时按 UNKNOWN（不猜测），允许 partial
 */
@Slf4j
@RestController
@RequestMapping("/v1/facts")
public class FactController {

    @Resource
    private FactsVerifyService factsVerifyService;

    @PostMapping("/verify")
    public Result<VerifyResponse> verify(@RequestBody @Valid VerifyRequest request) {
        return Result.success(factsVerifyService.verify(request));
    }
}
