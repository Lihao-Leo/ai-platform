package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.biz.feedback.FeedbackBiz;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;

/**
 * 用户反馈接口（企微侧边栏上报）
 */
@Slf4j
@RestController
@RequestMapping("/feedback")
public class FeedbackController {

    @Resource
    private FeedbackBiz feedbackBiz;

    /** 上报反馈（rating: 1=差评 -1=赞） */
    @PostMapping("/report")
    public Result<Map<String, Object>> report(@RequestParam String traceId,
                                              @RequestParam(required = false) String sessionId,
                                              @RequestParam(required = false) String userId,
                                              @RequestParam(required = false) String storeCode,
                                              @RequestParam int rating,
                                              @RequestParam(required = false) String reason,
                                              @RequestParam(required = false) String comment) {
        Long id = feedbackBiz.report(traceId, sessionId, userId, storeCode, rating, reason, comment);
        Map<String, Object> data = new HashMap<>();
        data.put("feedbackId", id);
        return Result.success(data);
    }
}
