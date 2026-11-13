package ps.lylb.ai.guide.service.trace;

import cn.hutool.core.util.IdUtil;
import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.dal.dataobject.TraceLogDO;
import ps.lylb.ai.guide.dal.mapper.TraceLogMapper;
import ps.lylb.ai.guide.model.request.ChatRequest;
import ps.lylb.ai.guide.model.response.ChatResponse;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 问答链路日志：RocketMQ 上报 → 消费者批量落库（ews_ai_trace_log）
 * 为什么要 MQ 而不是内存队列直写：服务重启/崩溃时内存队列会丢数据；
 * MQ broker 持久化保证 trace 不丢，且多节点天然汇聚、消费端可削峰攒批。
 * 发送失败降级：同步直写 trace 表（双保险，宁重复不丢失）。
 */
@Slf4j
@Service
public class TraceLogService {

    public static final String TOPIC = "AI_GUIDE_TRACE";

    /** 发送失败时的本地直写降级（双保险：宁重复不丢失） */
    @Resource
    private TraceLogMapper traceLogMapper;

    @Resource
    private RocketMQTemplate rocketMQTemplate;

    /**
     * 异步上报（asyncSend：非关键消息按规约异步，失败回调降级直写）
     */
    public void recordAsync(ChatRequest request, ChatResponse response, long costMs, int turnCount) {
        TraceLogDO row = buildRow(request, response, costMs, turnCount);
        try {
            Message<String> message = MessageBuilder.withPayload(JsonUtil.toJson(row))
                    .setHeader("KEYS", request.getMessageId()).build();
            rocketMQTemplate.asyncSend(TOPIC, message, new org.apache.rocketmq.client.producer.SendCallback() {
                @Override
                public void onSuccess(org.apache.rocketmq.client.producer.SendResult result) {
                }

                @Override
                public void onException(Throwable e) {
                    log.warn("trace MQ 发送失败，降级直写: {}", e.getMessage());
                    insertDirect(row);
                }
            });
        } catch (Exception e) {
            log.warn("trace MQ 发送异常，降级直写: {}", e.getMessage());
            insertDirect(row);
        }
    }

    /**
     * 同步直写（MQ 不可用时的降级路径）
     */
    public void insertDirect(TraceLogDO row) {
        try {
            traceLogMapper.insert(row);
        } catch (Exception e) {
            log.warn("trace 直写失败(仅告警): traceId={}, {}", row.getTraceId(), e.getMessage());
        }
    }

    private TraceLogDO buildRow(ChatRequest request, ChatResponse response, long costMs, int turnCount) {
        TraceLogDO row = new TraceLogDO();
        row.setId(IdUtil.getSnowflake(1, 1).nextId());
        row.setTraceId(request.getMessageId());
        row.setQuestion(request.getContent());
        row.setAnswer(response.getReply() == null ? "" :
                (response.getReply().length() > 2000 ? response.getReply().substring(0, 2000) : response.getReply()));
        row.setGrade(response.getGrade() == null ? "" : response.getGrade());
        row.setIntent(response.getIntentCode() == null ? "" : response.getIntentCode());
        row.setDegradeLevel(response.getDegradeLevel() == null ? "L0" : response.getDegradeLevel());
        row.setLatencyMs((int) costMs);
        row.setSessionId(request.getSessionId());
        row.setTurnCount(Math.max(turnCount, 1));
        row.setStoreCode(request.getStoreCode());
        row.setSource(StringUtils.hasText(request.getSource()) ? request.getSource() : "app");
        row.setMetadata(buildMetadata(request, response));
        row.setCreateTime(LocalDateTime.now());
        return row;
    }

    private String buildMetadata(ChatRequest request, ChatResponse response) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("user_id", request.getUserId());
        meta.put("grade", response.getGrade());
        meta.put("intentCode", response.getIntentCode());
        meta.put("degradeLevel", response.getDegradeLevel());
        meta.put("hitFaq", response.getHitFaq());
        if (response.getStages() != null) {
            Map<String, Object> stages = new LinkedHashMap<>();
            response.getStages().forEach(s -> stages.put(s.getStage(), s.getCostMs()));
            meta.put("stages", stages);
        }
        String json = JsonUtil.toJson(meta);
        return json != null && json.length() > 2000 ? json.substring(0, 2000) : json;
    }

}
