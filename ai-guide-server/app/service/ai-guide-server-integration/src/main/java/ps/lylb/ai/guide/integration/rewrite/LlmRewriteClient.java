package ps.lylb.ai.guide.integration.rewrite;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import ps.lylb.ai.guide.integration.config.RewriteProperties;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * LLM 查询改写客户端（Ollama OpenAI 兼容 /v1/chat/completions）
 * 输入：用户最新问题 + 对话上下文（最近几轮用户问题/上轮商品）
 * 输出：改写后的独立查询文本
 * 失败契约：抛 BusinessException，由 QueryRewriteService 回退规则拼接
 */
@Slf4j
@Component
public class LlmRewriteClient {

    private static final String SYSTEM_PROMPT =
            "你是电商导购的搜索查询改写器。结合对话上下文，把用户最新问题改写为可独立用于商品搜索的查询。"
            + "规则：1.把「这个/那个/它」等指代词替换为上下文中的具体商品名或品类词 "
            + "2.补全省略的内容 3.只输出改写后的查询文本，禁止任何解释或前后缀";

    @Resource
    private RewriteProperties rewriteProperties;

    @Resource(name = "llmRewriteRestTemplate")
    private RestTemplate llmRewriteRestTemplate;

    /**
     * 改写查询
     *
     * @param question 用户最新问题
     * @param context  对话上下文描述（最近几轮用户问题/上轮商品），可空
     * @return 改写后的查询文本（已 trim）
     */
    public String rewrite(String question, String context) {
        String url = rewriteProperties.getLlUrl() + "/v1/chat/completions";
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(message("system", SYSTEM_PROMPT));
        if (StringUtils.hasText(context)) {
            messages.add(message("user", "对话上下文：\n" + context));
        }
        messages.add(message("user", "用户最新问题：" + question));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> body = new HashMap<>();
        body.put("model", rewriteProperties.getLlModel());
        body.put("messages", messages);
        body.put("temperature", 0);
        Map<String, Object> options = new HashMap<>();
        options.put("num_predict", 48);
        body.put("options", options);
        body.put("keep_alive", "30m");   // 模型常驻，避免每次冷加载

        try {
            String resp = llmRewriteRestTemplate.postForObject(url,
                    new HttpEntity<>(JSON.toJSONString(body), headers), String.class);
            JSONObject root = JSON.parseObject(resp);
            String content = root.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content");
            if (!StringUtils.hasText(content)) {
                throw new BusinessException("LLM改写返回空");
            }
            return content.trim();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("LLM改写调用失败: {}", e.getMessage());
            throw new BusinessException("LLM改写调用失败: " + e.getMessage());
        }
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> m = new HashMap<>();
        m.put("role", role);
        m.put("content", content);
        return m;
    }

}
