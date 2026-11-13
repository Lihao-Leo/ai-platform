package ps.lylb.ai.guide.service.intent;

import ps.lylb.ai.guide.model.session.SessionContext;

/**
 * 查询改写服务（L2：纯规则，零 LLM）
 * 多轮指代消解与省略补全："那另一款呢"→ 补全为上一轮商品实体的完整查询
 */
public interface QueryRewriteService {

    /**
     * 规则改写
     *
     * @param content 当前问题
     * @param session 会话上下文（上一轮意图/槽位/引用商品）
     * @return 改写后的查询；无需改写时返回原文
     */
    String rewrite(String content, SessionContext session);

    /**
     * 是否检测到指代/省略（用于判定复述核验必要性）
     */
    boolean hasDeixis(String content);
}
