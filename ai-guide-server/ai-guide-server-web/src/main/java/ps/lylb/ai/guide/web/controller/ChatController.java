package ps.lylb.ai.guide.web.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ps.lylb.ai.guide.biz.chat.ChatBiz;
import ps.lylb.ai.guide.biz.idempotent.IdempotentService;
import ps.lylb.ai.guide.model.request.ChatRequest;
import ps.lylb.ai.guide.model.response.ChatResponse;
import ps.lylb.ai.guide.util.BusinessException;
import ps.lylb.ai.guide.util.JsonUtil;
import ps.lylb.ai.guide.util.Result;

import javax.annotation.Resource;
import javax.validation.Valid;

/**
 * 导购问答入口（L1 接入网关）
 * 网关路由：POST /api/guide/v1/chat → 本服务 /v1/chat
 */
@Slf4j
@RestController
@RequestMapping("/v1/chat")
public class ChatController {

    @Resource
    private ChatBiz chatBiz;

    @Resource
    private IdempotentService idempotentService;

    /**
     * 问答主链路（幂等：同 messageId 重放返回首次结果）
     */
    @PostMapping
    public Result<ChatResponse> chat(@RequestBody @Valid ChatRequest request) {
        // 幂等抢占：重复请求返回首次结果
        if (!idempotentService.tryAcquire(request.getMessageId())) {
            String cached = idempotentService.getCachedResult(request.getMessageId());
            if (cached != null && !"PROCESSING".equals(cached)) {
                log.info("幂等重放: messageId={}", request.getMessageId());
                ChatResponse cachedResponse = JsonUtil.fromJson(cached, ChatResponse.class);
                if (cachedResponse != null) {
                    return Result.success(cachedResponse);
                }
            }
            throw new BusinessException("相同messageId请求处理中，请勿重复提交");
        }
        return Result.success(chatBiz.chat(request));
    }
}
