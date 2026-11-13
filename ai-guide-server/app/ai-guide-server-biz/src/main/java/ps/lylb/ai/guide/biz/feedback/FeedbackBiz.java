package ps.lylb.ai.guide.biz.feedback;

import cn.hutool.core.util.IdUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.dal.dataobject.FeedbackDO;
import ps.lylb.ai.guide.dal.mapper.FeedbackMapper;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.time.LocalDateTime;

/**
 * 用户反馈（企微侧边栏上报）
 * 落 ews_ai_feedback（trace_id 幂等：重复上报按最新覆盖）；
 * 差评（rating=1）由 EvalCollectorService 采集入候选池，是线上质量挖掘最高优先级信号。
 */
@Slf4j
@Service
public class FeedbackBiz {

    @Resource
    private FeedbackMapper feedbackMapper;

    /**
     * 上报反馈
     *
     * @param traceId  关联链路ID（必填）
     * @param rating   1=差评 -1=赞
     * @return 反馈记录ID
     */
    public Long report(String traceId, String sessionId, String userId, String storeCode,
                       int rating, String reason, String comment) {
        if (!StringUtils.hasText(traceId)) {
            throw new BusinessException("traceId不能为空");
        }
        if (rating != 1 && rating != -1) {
            throw new BusinessException("rating仅支持 1(差评) / -1(赞)");
        }
        FeedbackDO exists = feedbackMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<FeedbackDO>()
                        .eq(FeedbackDO::getTraceId, traceId)
                        .last("LIMIT 1"));
        if (exists != null) {
            exists.setRating(rating);
            exists.setReason(reason == null ? "" : reason);
            exists.setComment(comment == null ? "" : comment);
            feedbackMapper.updateById(exists);
            return exists.getId();
        }
        FeedbackDO row = new FeedbackDO();
        row.setId(IdUtil.getSnowflake(1, 1).nextId());
        row.setTraceId(traceId);
        row.setSessionId(sessionId == null ? "" : sessionId);
        row.setUserId(userId == null ? "" : userId);
        row.setStoreCode(storeCode == null ? "" : storeCode);
        row.setRating(rating);
        row.setReason(reason == null ? "" : reason);
        row.setComment(comment == null ? "" : comment);
        row.setCreateBy("wecom-sidebar");
        row.setCreateTime(LocalDateTime.now());
        feedbackMapper.insert(row);
        return row.getId();
    }
}
