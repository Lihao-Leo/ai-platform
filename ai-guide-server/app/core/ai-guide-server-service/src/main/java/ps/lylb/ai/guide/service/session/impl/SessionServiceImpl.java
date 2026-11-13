package ps.lylb.ai.guide.service.session.impl;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.dal.dataobject.ChatSessionDO;
import ps.lylb.ai.guide.dal.mapper.ChatSessionMapper;
import ps.lylb.ai.guide.model.constants.RedisKeyConstants;
import ps.lylb.ai.guide.model.session.SessionContext;
import ps.lylb.ai.guide.util.JsonUtil;
import ps.lylb.ai.guide.service.session.SessionService;

import javax.annotation.Resource;
import java.time.Duration;
import java.util.List;

/**
 * 会话状态服务实现
 * Redis 故障时降级：仅 DB 读写（每轮一次，可接受）
 */
@Slf4j
@Service
public class SessionServiceImpl implements SessionService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ChatSessionMapper chatSessionMapper;

    @Override
    public SessionContext load(String sessionId, String userId, String storeCode, String channel) {
        SessionContext context = null;
        // Redis 主路径
        try {
            String cached = stringRedisTemplate.opsForValue().get(
                    String.format(RedisKeyConstants.SESSION_KEY, sessionId));
            if (StringUtils.hasText(cached)) {
                context = JsonUtil.fromJson(cached, SessionContext.class);
            }
        } catch (Exception e) {
            log.warn("会话Redis读取失败，降级DB: sessionId={}, {}", sessionId, e.getMessage());
        }
        // DB 兜底
        if (context == null) {
            ChatSessionDO dbRow = chatSessionMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ChatSessionDO>()
                            .eq(ChatSessionDO::getSessionId, sessionId)
                            .eq(ChatSessionDO::getIsDeleted, 0)
                            .last("LIMIT 1"));
            if (dbRow != null) {
                context = new SessionContext();
                context.setSessionId(dbRow.getSessionId());
                context.setUserId(dbRow.getUserId());
                context.setStoreCode(dbRow.getStoreCode());
                context.setChannel(dbRow.getChannel());
                context.setTurnCount(dbRow.getTurnCount());
                context.setLastIntentCode(dbRow.getLastIntent());
                context.setLastSlotsJson(dbRow.getLastSlots());
                context.setLastReferIds(parseIds(dbRow.getLastReferIds()));
                context.setLastReplyType(dbRow.getLastReplyType());
                context.setLastMessageId(dbRow.getLastMessageId());
                context.setStatus(dbRow.getStatus());
            }
        }
        if (context == null) {
            context = new SessionContext();
            context.setSessionId(sessionId);
            context.setUserId(userId);
            context.setStoreCode(storeCode);
            context.setChannel(StringUtils.hasText(channel) ? channel : "WECOM");
            context.setTurnCount(0);
            context.setStatus(1);
        }
        return context;
    }

    @Override
    public void save(SessionContext session) {
        // DB upsert
        try {
            upsertDb(session);
        } catch (Exception e) {
            log.error("会话DB落库失败: sessionId={}, {}", session.getSessionId(), e.getMessage());
        }
        // Redis 写
        try {
            stringRedisTemplate.opsForValue().set(
                    String.format(RedisKeyConstants.SESSION_KEY, session.getSessionId()),
                    JsonUtil.toJson(session),
                    Duration.ofSeconds(RedisKeyConstants.SESSION_TTL_SECONDS));
        } catch (Exception e) {
            log.warn("会话Redis写入失败: sessionId={}, {}", session.getSessionId(), e.getMessage());
        }
    }

    private void upsertDb(SessionContext session) {
        ChatSessionDO existing = chatSessionMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ChatSessionDO>()
                        .eq(ChatSessionDO::getSessionId, session.getSessionId())
                        .eq(ChatSessionDO::getIsDeleted, 0)
                        .last("LIMIT 1"));
        ChatSessionDO row = existing == null ? new ChatSessionDO() : existing;
        row.setSessionId(session.getSessionId());
        row.setUserId(session.getUserId());
        row.setStoreCode(session.getStoreCode());
        row.setChannel(session.getChannel());
        row.setTurnCount(session.getTurnCount());
        row.setLastIntent(session.getLastIntentCode());
        row.setLastSlots(session.getLastSlotsJson());
        row.setLastReferIds(JsonUtil.toJson(session.getLastReferIds()));
        row.setLastReplyType(session.getLastReplyType());
        row.setLastMessageId(session.getLastMessageId());
        row.setStatus(session.getStatus());
        if (existing == null) {
            row.setId(IdUtil.getSnowflake(1, 1).nextId());
            row.setCreateBy("guide-server");
            row.setUpdateBy("guide-server");
            chatSessionMapper.insert(row);
        } else {
            row.setUpdateBy("guide-server");
            chatSessionMapper.updateById(row);
        }
    }

    private List<String> parseIds(String json) {
        if (!StringUtils.hasText(json)) {
            return new java.util.ArrayList<>();
        }
        List<String> ids = JsonUtil.fromJson(json, new com.fasterxml.jackson.core.type.TypeReference<List<String>>() {
        });
        return ids == null ? new java.util.ArrayList<>() : ids;
    }
}
