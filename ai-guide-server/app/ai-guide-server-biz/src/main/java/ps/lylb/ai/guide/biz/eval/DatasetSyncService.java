package ps.lylb.ai.guide.biz.eval;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import ps.lylb.ai.guide.dal.dataobject.EvalCaseDO;
import ps.lylb.ai.guide.dal.mapper.EvalCaseMapper;
import ps.lylb.ai.guide.integration.langfuse.LangfuseClient;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 评测集投影同步器（业务库 ews_ai_eval_case → Langfuse Dataset，单向）
 * 主从契约（技术方案 §3.5）：业务库是唯一编辑入口，Langfuse UI 对评测集数据只读；
 * 幂等键 metadata.sid = case_no；item id 回写 langfuse_item_id（run-item 关联依赖）。
 * 失败不阻塞评测：runner 读业务库，仅 run-item 关联依赖本同步器产物。
 */
@Slf4j
@Service
public class DatasetSyncService {

    /** category → Langfuse dataset 名 */
    private static final Map<String, String> DATASET_BY_CATEGORY = new HashMap<>();
    static {
        DATASET_BY_CATEGORY.put("intent", "guide-intent-regression");
        DATASET_BY_CATEGORY.put("retrieval", "guide-retrieval-golden");
        DATASET_BY_CATEGORY.put("e2e", "guide-e2e-golden");
        DATASET_BY_CATEGORY.put("online", "guide-online-mined");
    }

    @Resource
    private EvalCaseMapper evalCaseMapper;

    /** Langfuse 可选依赖：langfuse.enabled=false 时投影静默跳过 */
    @Resource
    private org.springframework.beans.factory.ObjectProvider<LangfuseClient> langfuseClientProvider;

    /**
     * 全量同步启用用例到 Langfuse（幂等；每日兜底对账 + 手动触发）
     *
     * @return {synced, skipped, failed, langfuseAvailable}
     */
    public Map<String, Object> syncAll() {
        Map<String, Object> result = new LinkedHashMap<>();
        LangfuseClient client = langfuseClientProvider.getIfAvailable();
        if (client == null) {
            result.put("langfuseAvailable", false);
            result.put("synced", 0);
            return result;
        }
        // dataset 预建
        for (String ds : DATASET_BY_CATEGORY.values()) {
            client.ensureDataset(ds, "ai-guide-server 评测集（业务库 ews_ai_eval_case 投影，sid=case_no）");
        }
        List<EvalCaseDO> cases = evalCaseMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<EvalCaseDO>()
                        .eq(EvalCaseDO::getEnabled, 1)
                        .eq(EvalCaseDO::getIsDeleted, 0));
        int synced = 0;
        int failed = 0;
        for (EvalCaseDO evalCase : cases) {
            try {
                if (syncOne(client, evalCase) != null) {
                    synced++;
                }
            } catch (Exception e) {
                failed++;
                log.warn("用例投影失败(仅计数): caseNo={}, {}", evalCase.getCaseNo(), e.getMessage());
            }
        }
        result.put("langfuseAvailable", true);
        result.put("total", cases.size());
        result.put("synced", synced);
        result.put("failed", failed);
        log.info("DatasetSync 全量完成: {}", result);
        return result;
    }

    /**
     * 单条投影（adopt 后 / runner 关联前补同步）
     *
     * @return datasetItemId，Langfuse 不可用返回 null
     */
    public String syncOne(EvalCaseDO evalCase) {
        LangfuseClient client = langfuseClientProvider.getIfAvailable();
        return client == null ? null : syncOne(client, evalCase);
    }

    private String syncOne(LangfuseClient client, EvalCaseDO evalCase) {
        String dataset = DATASET_BY_CATEGORY.getOrDefault(
                StringUtils.hasText(evalCase.getCategory()) ? evalCase.getCategory() : "intent",
                "guide-intent-regression");
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("content", evalCase.getQuestion());
        input.put("storeCode", evalCase.getStoreCode());
        // 点名 SKU 注入：沿用 runner 的 expectedSourceIds 注入语义（≤10 个）
        if (StringUtils.hasText(evalCase.getExpectedSourceIds())
                && evalCase.getExpectedSourceIds().contains(",")) {
            String[] ids = evalCase.getExpectedSourceIds().split(",");
            if (ids.length <= 10) {
                input.put("mentionedSkuIds", java.util.Arrays.asList(ids));
            }
        }
        JSONObject meta = StringUtils.hasText(evalCase.getMetadata())
                ? JSON.parseObject(evalCase.getMetadata()) : new JSONObject();
        meta.put("sid", evalCase.getCaseNo());
        meta.put("expectedIntent", evalCase.getExpectedIntent());
        meta.put("expectedSourceIds", evalCase.getExpectedSourceIds());
        meta.put("expectedKeywords", evalCase.getExpectedKeywords());
        meta.put("category", evalCase.getCategory());
        if (!StringUtils.hasText(meta.getString("source"))) {
            meta.put("source", "db");
        }
        String itemId = client.upsertDatasetItem(dataset, evalCase.getCaseNo(),
                input, evalCase.getExpectedOutput(), meta);
        if (StringUtils.hasText(itemId)
                && (!itemId.equals(evalCase.getLangfuseItemId())
                    || evalCase.getLangfuseSyncedAt() == null)) {
            evalCase.setLangfuseItemId(itemId);
            evalCase.setLangfuseSyncedAt(LocalDateTime.now());
            evalCase.setUpdateBy("dataset-sync");
            evalCaseMapper.updateById(evalCase);
        }
        return itemId;
    }

    /** 每日兜底对账（凌晨 3:50，错开采集窗口）：以 DB 为准覆盖投影 */
    @Scheduled(cron = "${eval.sync.cron:0 50 3 * * ?}")
    public void scheduledSync() {
        try {
            syncAll();
        } catch (Exception e) {
            log.error("定时投影同步失败(仅告警): {}", e.getMessage());
        }
    }
}
