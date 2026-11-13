package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.model.request.admin.FaqCreateRequest;
import ps.lylb.ai.guide.model.request.admin.FaqPageRequest;
import ps.lylb.ai.guide.model.request.admin.FaqUpdateRequest;
import ps.lylb.ai.guide.model.response.FaqVO;
import ps.lylb.ai.guide.service.faq.FaqService;
import ps.lylb.ai.guide.util.PageResponse;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * FAQ 管理（A 类直答知识源）
 */
@Slf4j
@RestController
@RequestMapping("/faq")
public class FaqController {

    @Resource
    private FaqService faqService;

    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid FaqCreateRequest request) {
        return Result.success(faqService.create(request));
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid FaqUpdateRequest request) {
        faqService.update(request);
        return Result.success();
    }

    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        faqService.deleteById(id);
        return Result.success();
    }

    @GetMapping("/get")
    public Result<FaqVO> getById(@RequestParam Long id) {
        return Result.success(faqService.getById(id));
    }

    @PostMapping("/page")
    public Result<PageResponse<FaqVO>> page(FaqPageRequest request) {
        return Result.success(faqService.page(request));
    }
}
