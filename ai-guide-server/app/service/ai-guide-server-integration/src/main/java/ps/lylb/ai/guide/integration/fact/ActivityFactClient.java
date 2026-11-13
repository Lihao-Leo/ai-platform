package ps.lylb.ai.guide.integration.fact;

import java.util.List;
import java.util.Map;

/**
 * 活动事实客户端（档期边界窗口强制回源由缓存层控制）
 */
public interface ActivityFactClient {

    /**
     * 批量查询活动事实（档期/状态）
     *
     * @param activityIds 活动列表
     * @return activityId → 活动事实
     */
    Map<String, ActivityFact> batchQuery(List<String> activityIds);
}
