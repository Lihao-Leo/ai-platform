package ps.lylb.ai.guide.service.intent;

import ps.lylb.ai.guide.model.intent.IntentResult;
import ps.lylb.ai.guide.model.response.IntentConfigVO;

import java.util.List;

/**
 * 意图分类服务（L2：规则+词典，零 LLM —— R1 流量漏斗）
 * 数据驱动：类目定义/触发词典/优先级全部来自意图配置表
 */
public interface IntentService {

    /**
     * 意图分类
     *
     * @param content       用户问题
     * @param intentConfigs 启用的意图配置（priority 降序，由 biz 层规则缓存传入）
     * @return 分类结果（未命中返回兜底闲聊）
     */
    IntentResult classify(String content, List<IntentConfigVO> intentConfigs);
}
