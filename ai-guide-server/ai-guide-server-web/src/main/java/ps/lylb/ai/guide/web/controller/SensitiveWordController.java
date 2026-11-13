package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordCreateRequest;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordPageRequest;
import ps.lylb.ai.guide.model.request.admin.SensitiveWordUpdateRequest;
import ps.lylb.ai.guide.model.response.SensitiveWordVO;
import ps.lylb.ai.guide.service.sensitive.SensitiveWordService;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.HashMap;
import java.util.Map;

/**
 * 敏感词管理（变更分级 L1：运营自助，热生效走 /ops/rule/refresh）
 */
@Slf4j
@RestController
@RequestMapping("/sensitive-word")
public class SensitiveWordController {

    @Resource
    private SensitiveWordService sensitiveWordService;

    @Resource
    private ps.lylb.ai.guide.biz.sensitive.SensitiveWordFilter sensitiveWordFilter;

    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid SensitiveWordCreateRequest request) {
        return Result.success(sensitiveWordService.create(request));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid SensitiveWordUpdateRequest request) {
        sensitiveWordService.update(request);
        return Result.success();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        sensitiveWordService.deleteById(id);
        return Result.success();
    }

    @GetMapping("/get")
    public Result<SensitiveWordVO> getById(@RequestParam Long id) {
        return Result.success(sensitiveWordService.getById(id));
    }

    @PostMapping("/page")
    public Result<PageResponse<SensitiveWordVO>> page(SensitiveWordPageRequest request) {
        return Result.success(sensitiveWordService.page(request));
    }

    /**
     * 当前生效词数（词树状态）
     */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Map<String, Object> data = new HashMap<>();
        data.put("wordCount", sensitiveWordFilter.getWordCount());
        return Result.success(data);
    }
}
