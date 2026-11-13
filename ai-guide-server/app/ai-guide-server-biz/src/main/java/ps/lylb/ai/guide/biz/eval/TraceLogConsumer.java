package ps.lylb.ai.guide.biz.eval;

import cn.hutool.core.util.IdUtil;
import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.dal.dataobject.TraceLogDO;
import ps.lylb.ai.guide.dal.mapper.TraceLogMapper;

import javax.annotation.Resource;
import java.time.LocalDateTime;

/**
 * trace 消费者：AI_GUIDE_TRACE → 批量落库 ews_ai_trace_log
 * 多节点部署时消费组自动负载均衡；服务重启消息在 broker 持久化不丢
 */
@Slf4j
@Component
public class TraceLogConsumer implements RocketMQListener<String> {

    @Resource
    private TraceLogMapper traceLogMapper;

    @Override
    public void onMessage(String message) {
        try {
            TraceLogDO row = com.alibaba.fastjson.JSON.parseObject(message, TraceLogDO.class);
            if (row.getId() == null) {
                row.setId(cn.hutool.core.util.IdUtil.getSnowflake(1, 1).nextId());
            }
            row.setCreateTime(java.time.LocalDateTime.now());
            traceLogMapper.insert(row);
        } catch (Exception e) {
            log.warn("trace 消费落库失败(仅告警): {}", e.getMessage());
        }
    }
}
