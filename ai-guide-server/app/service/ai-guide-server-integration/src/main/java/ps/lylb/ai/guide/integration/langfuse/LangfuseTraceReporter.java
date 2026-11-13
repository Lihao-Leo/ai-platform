package ps.lylb.ai.guide.integration.langfuse;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.integration.langfuse.LangfuseProperties;
import ps.lylb.ai.guide.model.dto.TraceSpanDTO;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Langfuse 观测上报器（通路 B：HTTP 直推 Ingestion API，与 RocketMQ 数据管道相互独立）
 * 富 trace 结构（对齐 Dify 平台粒度）：
 * - trace-create：问答主 trace（input=问题 / output=回答 / metadata=分级·意图·降级·耗时）
 * - span-create × N：每个 stage 一条子 span（L1/L2/L3/L3.5/L4/GOVERN，带 begin/end/业务数据）
 * 异步执行，失败仅告警（观测通路不阻塞主链路）
 */
@Slf4j
@Component
public class LangfuseTraceReporter {

    @Resource
    private LangfuseProperties properties;

    @Resource(name = "langfuseRestTemplate")
    private RestTemplate langfuseRestTemplate;

    /** 异步上报（单线程顺序发送，失败仅告警） */
    private final java.util.concurrent.ExecutorService REPORT_EXECUTOR =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "langfuse-reporter");
                t.setDaemon(true);
                return t;
            });

    /**
     * 富 trace 上报：主 trace + 逐 stage span
     *
     * @param messageId 链路 ID
     * @param question  用户问题
     * @param answer    回答
     * @param grade     分级
     * @param intent    意图
     * @param degradeLevel 降级级别
     * @param costMs    端到端耗时
     * @param sessionId 会话 ID
     * @param storeCode 门店
     * @param userId    用户
     * @param source    流量来源（app=线上 / eval=评测自产）
     * @param extra     企微侧业务上下文（客户/订单/标签，透传即报）
     * @param stages    各 stage 耗时与业务数据（可为 null）
     */
    public void reportTrace(String messageId, String question, String answer,
                            String grade, String intent, String degradeLevel,
                            long costMs, String sessionId, String storeCode, String userId,
                            String source, List<TraceSpanDTO> stages) {
        if (!properties.isEnabled() || !StringUtils.hasText(properties.getPublicKey())
                || !StringUtils.hasText(properties.getSecretKey())) {
            return;   // 未配置 Key：静默跳过
        }
        List<TraceSpanDTO> stageList = stages;
        String questionFinal = question;
        String answerFinal = answer;
        String gradeFinal = grade;
        String intentFinal = intent;
        String degradeFinal = degradeLevel;
        long costFinal = costMs;
        String sessionFinal = sessionId;
        String storeFinal = storeCode;
        String userFinal = userId;
        String sourceFinal = source;
        REPORT_EXECUTOR.execute(() -> {
            try {
                doReport(messageId, questionFinal, answerFinal, gradeFinal, intentFinal,
                        degradeFinal, costFinal, sessionFinal, storeFinal, userFinal, sourceFinal, stageList);
            } catch (Exception e) {
                log.warn("Langfuse 上报失败(仅告警): messageId={}, {}", messageId, e.getMessage());
            }
        });
    }

    private void doReport(String messageId, String question, String answer,
                          String grade, String intent, String degradeLevel,
                          long costMs, String sessionId, String storeCode, String userId,
                          String source, List<TraceSpanDTO> stages) {
        long now = System.currentTimeMillis();
        JSONArray batch = new JSONArray();

        // ===== 主 trace =====
        JSONObject traceEvent = new JSONObject();
        traceEvent.put("type", "trace-create");
        traceEvent.put("id", messageId);
        traceEvent.put("timestamp", iso(now - costMs));
        JSONObject traceBody = new JSONObject();
        traceBody.put("id", messageId);
        traceBody.put("timestamp", iso(now - costMs));
        traceBody.put("name", "guide-chat");
        traceBody.put("sessionId", sessionId == null ? "" : sessionId);
        traceBody.put("input", question == null ? "" : question);
        traceBody.put("output", answer == null ? "" : answer);
        Map<String, Object> meta = new java.util.LinkedHashMap<>();
        meta.put("grade", grade);
        meta.put("intent", intent);
        meta.put("degradeLevel", degradeLevel);
        meta.put("costMs", costMs);
        meta.put("storeCode", storeCode);
        meta.put("userId", userId);
        meta.put("source", source == null ? "app" : source);
        if (stages != null) {
            Map<String, Object> stageMap = new java.util.LinkedHashMap<>();
            stages.forEach(s -> stageMap.put(s.getStage() + "(" + s.getCostMs() + "ms)", s.getBusinessData()));
            meta.put("stages", stageMap);
        }
        traceBody.put("metadata", meta);
        traceEvent.put("body", traceBody);
        batch.add(traceEvent);

        // ===== 逐 stage span（对齐 Dify 节点粒度）=====
        if (stages != null) {
            for (TraceSpanDTO span : stages) {
                JSONObject spanEvent = new JSONObject();
                spanEvent.put("type", "span-create");
                spanEvent.put("id", UUID.randomUUID().toString());
                spanEvent.put("timestamp", iso(span.getBeginTime()));
                JSONObject spanBody = new JSONObject();
                spanBody.put("id", UUID.randomUUID().toString());
                spanBody.put("startTime", iso(span.getBeginTime()));
                spanBody.put("endTime", iso(span.getBeginTime() + span.getCostMs()));
                spanBody.put("name", span.getStage());
                spanBody.put("traceId", messageId);
                spanBody.put("parentObservationId", messageId);
                spanBody.put("metadata", span.getBusinessData() == null ? new HashMap<>() : span.getBusinessData());
                spanEvent.put("body", spanBody);
                batch.add(spanEvent);
            }
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        headers.set("Authorization", basicAuth());
        // Langfuse v4 ingestion 请求体必须 {"batch":[...]} 对象包裹（裸数组会 400）
        JSONObject envelope = new JSONObject();
        envelope.put("batch", batch);
        // trace 级 stages 汇总与各 span metadata 持有同一 Map 实例，
        // fastjson 默认把重复引用序列化为 {"$ref":...}，Langfuse 落库即失去业务数据 → 必须关闭引用检测
        String payload = com.alibaba.fastjson.JSON.toJSONString(envelope,
                com.alibaba.fastjson.serializer.SerializerFeature.DisableCircularReferenceDetect);
        langfuseRestTemplate.exchange(properties.getUrl() + "/api/public/ingestion",
                org.springframework.http.HttpMethod.POST,
                new HttpEntity<>(payload, headers), String.class);
        log.debug("Langfuse 富 trace 上报: messageId={}, spans={}", messageId, stages == null ? 0 : stages.size());
    }

    private String basicAuth() {
        String token = Base64.getEncoder().encodeToString(
                (properties.getPublicKey() + ":" + properties.getSecretKey())
                        .getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    private String iso(long epochMs) {
        return java.time.Instant.ofEpochMilli(epochMs).toString();
    }
}
