package ps.lylb.ai.guide.service.intent.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.integration.config.RewriteProperties;
import ps.lylb.ai.guide.integration.rewrite.LlmRewriteClient;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.model.session.SessionContext;
import ps.lylb.ai.guide.service.intent.QueryRewriteService;
import ps.lylb.ai.guide.util.JsonUtil;

import javax.annotation.Resource;
import java.util.StringJoiner;

/**
 * 查询改写服务实现（LLM 优先 + 规则降级）
 * 第一级：Qwen 小模型改写（指代消解/补全，R1 允许的 L2 小模型）
 * 第二级：规则拼接（确定性降级）
 */
@Slf4j
@Service
public class QueryRewriteServiceImpl implements QueryRewriteService {

    @Resource
    private RewriteProperties rewriteProperties;

    @Resource
    private LlmRewriteClient llmRewriteClient;

    /** 指代/省略词表 */
    private static final String[] DEIXIS_WORDS = {
            "那个", "这个", "它", "另一款", "上面", "刚才", "同款", "这款呢", "还有吗",
            "呢？", "呢?"
    };

    @Override
    public String rewrite(String content, SessionContext session) {
        if (!StringUtils.hasText(content)) {
            return content;
        }
        boolean hasContext = session != null
                && ((session.getLastReferIds() != null && !session.getLastReferIds().isEmpty())
                    || StringUtils.hasText(session.getLastSlotsJson()));
        // 触发条件：指代词，或（有会话上文且问题很短——疑似省略）
        boolean needRewrite = hasDeixis(content)
                || (session != null
                    && session.getTurnCount() != null && session.getTurnCount() > 0
                    && content.trim().length() <= 10 && hasContext);
        if (!needRewrite) {
            return content;
        }
        // ===== 第一级：LLM 小模型改写（Qwen1.5B，指代消解质量优于规则）=====
        if (rewriteProperties.isLlmEnabled()) {
            try {
                String context = buildLlmContext(session);
                String rewritten = llmRewriteClient.rewrite(content, context);
                // 输出防御：非空、长度合理、非拒答腔、与原句不同才采纳
                if (StringUtils.hasText(rewritten) && rewritten.length() <= 100
                        && !rewritten.contains("抱歉") && !rewritten.contains("无法")
                        && !rewritten.trim().equals(content.trim())) {
                    log.info("LLM多轮改写: \"{}\" -> \"{}\"", content, rewritten);
                    return rewritten.trim();
                }
                log.debug("LLM改写结果不可用，回退规则: {}", rewritten);
            } catch (Exception e) {
                log.info("LLM改写不可用，回退规则拼接: {}", e.getMessage());
            }
        }
        // ===== 第二级：规则拼接（降级路径）=====
        return rewriteByRules(content, session);
    }

    /**
     * 构建 LLM 改写上下文（最近几轮用户问题 + 上轮商品/槽位）
     */
    private String buildLlmContext(SessionContext session) {
        StringJoiner ctx = new StringJoiner("\n");
        if (session.getRecentQueries() != null && !session.getRecentQueries().isEmpty()) {
            java.util.List<String> recent = session.getRecentQueries();
            int from = Math.max(0, recent.size() - 3);
            for (int i = from; i < recent.size(); i++) {
                ctx.add("用户此前提问：" + recent.get(i));
            }
        }
        if (StringUtils.hasText(session.getLastSlotsJson())) {
            SlotResult lastSlots = JsonUtil.fromJson(session.getLastSlotsJson(), SlotResult.class);
            if (lastSlots != null) {
                if (StringUtils.hasText(lastSlots.getCategory())) {
                    ctx.add("品类：" + lastSlots.getCategory());
                }
                if (StringUtils.hasText(lastSlots.getBrand())) {
                    ctx.add("品牌：" + lastSlots.getBrand());
                }
            }
        }
        if (session.getLastReferIds() != null && !session.getLastReferIds().isEmpty()) {
            ctx.add("最近提及商品：" + String.join("、", session.getLastReferIds()));
        }
        return ctx.toString();
    }

    /**
     * 规则拼接改写（LLM 不可用的降级路径）
     */
    private String rewriteByRules(String content, SessionContext session) {
        if (session == null || !hasDeixis(content)) {
            return content;
        }
        SlotResult lastSlots = null;
        if (StringUtils.hasText(session.getLastSlotsJson())) {
            lastSlots = JsonUtil.fromJson(session.getLastSlotsJson(), SlotResult.class);
        }
        boolean noSlots = lastSlots == null || lastSlots.isEmpty();
        boolean noRefers = session.getLastReferIds() == null || session.getLastReferIds().isEmpty();
        if (noSlots && noRefers) {
            return content;
        }
        StringJoiner supplement = new StringJoiner(" ");
        if (!noSlots) {
            if (StringUtils.hasText(lastSlots.getCategory())) {
                supplement.add(lastSlots.getCategory());
            }
            if (StringUtils.hasText(lastSlots.getBrand())) {
                supplement.add(lastSlots.getBrand());
            }
        }
        if (!noRefers) {
            supplement.add(String.join(" ", session.getLastReferIds()));
        }
        String rewritten = content.trim() + " " + supplement;
        log.info("规则多轮改写: \"{}\" -> \"{}\"", content, rewritten);
        return rewritten;
    }

    @Override
    public boolean hasDeixis(String content) {
        if (!StringUtils.hasText(content)) {
            return false;
        }
        for (String deixis : DEIXIS_WORDS) {
            if (content.contains(deixis)) {
                return true;
            }
        }
        return false;
    }
}
