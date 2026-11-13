package ps.lylb.ai.guide.service.session;

import ps.lylb.ai.guide.model.session.SessionContext;

/**
 * 会话状态服务（Agent Service 会话层）
 * Redis 主存储（TTL 30min），DB 同步落库（单条 upsert，量小）
 */
public interface SessionService {

    /**
     * 加载会话（不存在返回新建上下文，不落库）
     */
    SessionContext load(String sessionId, String userId, String storeCode, String channel);

    /**
     * 保存会话（Redis 写 + DB upsert）
     */
    void save(SessionContext session);
}
