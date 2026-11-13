package ps.lylb.ai.guide.service.verify.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.integration.fact.ActivityFact;
import ps.lylb.ai.guide.integration.fact.PriceFact;
import ps.lylb.ai.guide.integration.fact.ProductFact;
import ps.lylb.ai.guide.integration.fact.StockFact;
import ps.lylb.ai.guide.model.enums.ExcludeReasonEnum;
import ps.lylb.ai.guide.model.enums.FactStatusEnum;
import ps.lylb.ai.guide.model.facts.ExcludedItem;
import ps.lylb.ai.guide.model.facts.FactItem;
import ps.lylb.ai.guide.model.facts.FactsPackage;
import ps.lylb.ai.guide.model.request.VerifyRequest;
import ps.lylb.ai.guide.model.response.VerifyResponse;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.service.verify.FactsCacheService;
import ps.lylb.ai.guide.service.verify.FactsVerifyService;
import ps.lylb.ai.guide.util.BusinessException;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L3.5 事实核验实现（单趟批量流）
 * 回源编排：商品→价格→库存→活动，每类事实一次批量调用（≥20 ID，字段级 TTL 缓存在缓存层）；
 * 不使用 future 并行阻塞（harness 规约）。
 * 剔除：OFF_SHELF / NOT_IN_STORE / ACTIVITY_ENDED / NOT_FOUND；
 * 价格缺失 → forbidden_topics（禁提价格）；库存 0 → 保留商品话术改调货（stock_hint）；
 * 回源异常 → UNKNOWN 不猜测，并加禁提话题（宁可少说不可错说）。
 */
@Slf4j
@Service
public class FactsVerifyServiceImpl implements FactsVerifyService {

    private static final DateTimeFormatter DATETIME_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    @Value("${guide.verify.timeout-ms:250}")
    private long verifyTimeoutMs;

    @Resource
    private FactsCacheService factsCacheService;

    @Override
    public FactsPackage verifyAndPackage(List<Candidate> candidates, String storeCode, String disclaimer) {
        long begin = System.currentTimeMillis();
        FactsPackage factsPackage = new FactsPackage();
        factsPackage.setVerifyBatchId(newBatchId());
        factsPackage.setDisclaimer(disclaimer);
        if (candidates == null || candidates.isEmpty()) {
            factsPackage.setAliveCount(0);
            factsPackage.setAnswerGround("");
            return factsPackage;
        }
        List<Candidate> skuCandidates = new ArrayList<>();
        List<Candidate> activityCandidates = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if ("ACTIVITY".equals(candidate.getSourceType())) {
                activityCandidates.add(candidate);
            } else {
                skuCandidates.add(candidate);
            }
        }
        // ---- SKU：商品 → (存活)价格/库存 ----
        List<Candidate> aliveSkus = new ArrayList<>();
        Map<String, ProductFact> productMap = Collections.emptyMap();
        boolean skuFetchFailed = false;
        if (!skuCandidates.isEmpty()) {
            try {
                productMap = factsCacheService.batchGetProducts(ids(skuCandidates), storeCode);
            } catch (BusinessException e) {
                // 批量失败 ≠ 查无：全部转 UNKNOWN 处理，不猜测
                log.warn("商品事实批量回源失败(转UNKNOWN): {}", e.getMessage());
                skuFetchFailed = true;
                addForbiddenTopic(factsPackage, "价格");
                addForbiddenTopic(factsPackage, "库存");
            }
            if (!skuFetchFailed) {
                for (Candidate candidate : skuCandidates) {
                    ProductFact product = productMap.get(candidate.getSourceId());
                    if (product == null) {
                        exclude(factsPackage, candidate, ExcludeReasonEnum.NOT_FOUND);
                    } else if (!product.isOnSale()) {
                        exclude(factsPackage, candidate, ExcludeReasonEnum.OFF_SHELF);
                    } else if (!product.isAvailableInStore(storeCode)) {
                        exclude(factsPackage, candidate, ExcludeReasonEnum.NOT_IN_STORE);
                    } else {
                        aliveSkus.add(candidate);
                    }
                }
            }
        }
        Map<String, PriceFact> priceMap = Collections.emptyMap();
        Map<String, StockFact> stockMap = Collections.emptyMap();
        if (!aliveSkus.isEmpty()) {
            try {
                priceMap = factsCacheService.batchGetPrices(ids(aliveSkus));
            } catch (BusinessException e) {
                log.warn("价格事实批量回源失败(禁提价格): {}", e.getMessage());
                addForbiddenTopic(factsPackage, "价格");
            }
            try {
                stockMap = factsCacheService.batchGetStocks(ids(aliveSkus), storeCode);
            } catch (BusinessException e) {
                log.warn("库存事实批量回源失败(禁提库存): {}", e.getMessage());
                addForbiddenTopic(factsPackage, "库存");
            }
        }
        // ---- 活动 ----
        Map<String, ActivityFact> activityMap = Collections.emptyMap();
        boolean activityUnknown = false;
        if (!activityCandidates.isEmpty()) {
            try {
                activityMap = factsCacheService.batchGetActivities(ids(activityCandidates));
            } catch (BusinessException e) {
                log.warn("活动事实批量回源失败(禁提档期): {}", e.getMessage());
                activityUnknown = true;
                addForbiddenTopic(factsPackage, "活动档期");
            }
            if (!activityUnknown) {
                // 活动剔除：查无 / 已结束 / 不在本店
                for (Candidate candidate : activityCandidates) {
                    ActivityFact activity = activityMap.get(candidate.getSourceId());
                    if (activity == null) {
                        exclude(factsPackage, candidate, ExcludeReasonEnum.NOT_FOUND);
                    } else if (activity.isEnded()
                            || (activity.getEndAt() != null && activity.getEndAt().isBefore(LocalDateTime.now()))) {
                        exclude(factsPackage, candidate, ExcludeReasonEnum.ACTIVITY_ENDED);
                    } else if (activity.getStoreScope() != null && !"*".equals(activity.getStoreScope())
                            && (storeCode == null || !activity.getStoreScope().contains(storeCode))) {
                        exclude(factsPackage, candidate, ExcludeReasonEnum.NOT_IN_STORE);
                    }
                }
            }
        }
        // ---- 单趟组装存活事实（保持候选优先序）----
        long snapshot = System.currentTimeMillis();
        for (Candidate candidate : skuCandidates) {
            if (skuFetchFailed) {
                // 商品批量回源失败：UNKNOWN，不猜测
                factsPackage.addItem(FactItem.builder()
                        .sourceId(candidate.getSourceId())
                        .sourceType("SKU")
                        .fields(new LinkedHashMap<>())
                        .status(FactStatusEnum.UNKNOWN.getCode())
                        .snapshotAt(snapshot)
                        .build());
                continue;
            }
            ProductFact product = productMap.get(candidate.getSourceId());
            if (product == null || isExcluded(factsPackage, candidate.getSourceId())) {
                continue;
            }
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("title", nullSafe(product.getTitle()));
            fields.put("brand", nullSafe(product.getBrand()));
            fields.put("category", nullSafe(product.getCategory()));
            fields.put("sale_status", product.getSaleStatus());
            fields.put("store_scope", nullSafe(product.getStoreScope()));
            FactStatusEnum status = FactStatusEnum.OK;
            PriceFact price = priceMap.get(candidate.getSourceId());
            if (price != null && price.getPrice() != null) {
                fields.put("price", price.getPrice().toPlainString());
                if (price.getOriginalPrice() != null) {
                    fields.put("original_price", price.getOriginalPrice().toPlainString());
                }
            } else if (price != null) {
                // 回源成功但价格字段缺失：部分缺失，禁提价格
                status = FactStatusEnum.PARTIAL;
                addForbiddenTopic(factsPackage, "价格");
            } else {
                status = FactStatusEnum.UNKNOWN;
                addForbiddenTopic(factsPackage, "价格");
            }
            StockFact stock = stockMap.get(candidate.getSourceId());
            if (stock != null && stock.getQuantity() != null) {
                fields.put("stock_quantity", String.valueOf(stock.getQuantity()));
                if (stock.getQuantity() == 0) {
                    // 库存 0：保留商品但话术改调货/到货通知，不承诺现货
                    fields.put("stock_hint", "NEED_TRANSFER");
                }
            } else if (stock != null) {
                status = FactStatusEnum.PARTIAL;
                addForbiddenTopic(factsPackage, "库存");
            } else {
                status = FactStatusEnum.UNKNOWN;
                addForbiddenTopic(factsPackage, "库存");
            }
            factsPackage.addItem(FactItem.builder()
                    .sourceId(candidate.getSourceId())
                    .sourceType("SKU")
                    .fields(fields)
                    .status(status.getCode())
                    .snapshotAt(snapshot)
                    .build());
        }
        for (Candidate candidate : activityCandidates) {
            ActivityFact activity = activityMap.get(candidate.getSourceId());
            if (activity == null || isExcluded(factsPackage, candidate.getSourceId())) {
                if (activityUnknown && activity == null && !isExcluded(factsPackage, candidate.getSourceId())) {
                    factsPackage.addItem(FactItem.builder()
                            .sourceId(candidate.getSourceId())
                            .sourceType("ACTIVITY")
                            .fields(new LinkedHashMap<>())
                            .status(FactStatusEnum.UNKNOWN.getCode())
                            .snapshotAt(snapshot)
                            .build());
                }
                continue;
            }
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("title", nullSafe(activity.getTitle()));
            fields.put("activity_desc", nullSafe(activity.getDescription()));
            fields.put("activity_phase", activity.getPhase());
            fields.put("activity_start", activity.getStartAt() == null ? "" : activity.getStartAt().format(DATETIME_FORMAT));
            fields.put("activity_end", activity.getEndAt() == null ? "" : activity.getEndAt().format(DATETIME_FORMAT));
            fields.put("store_scope", nullSafe(activity.getStoreScope()));
            factsPackage.addItem(FactItem.builder()
                    .sourceId(candidate.getSourceId())
                    .sourceType("ACTIVITY")
                    .fields(fields)
                    .status(FactStatusEnum.OK.getCode())
                    .snapshotAt(snapshot)
                    .build());
        }
        factsPackage.setAliveCount(countAlive(factsPackage.getItems()));
        factsPackage.setAnswerGround(renderAnswerGround(factsPackage.getItems()));
        long cost = System.currentTimeMillis() - begin;
        log.info("核验完成: batch={}, candidates={}, alive={}, excluded={}, forbidden={}, cost={}ms",
                factsPackage.getVerifyBatchId(), candidates.size(), factsPackage.getAliveCount(),
                factsPackage.getExcluded().size(), factsPackage.getForbiddenTopics().size(), cost);
        return factsPackage;
    }

    @Override
    public VerifyResponse verify(VerifyRequest request) {
        long begin = System.currentTimeMillis();
        List<Candidate> candidates = new ArrayList<>(request.getIds().size());
        for (String id : request.getIds()) {
            candidates.add(Candidate.builder()
                    .sourceId(id)
                    // ID 前缀路由：A=活动，其余=SKU
                    .sourceType(id.startsWith("A") ? "ACTIVITY" : "SKU")
                    .score(0.0)
                    .snippet("")
                    .build());
        }
        FactsPackage factsPackage = verifyAndPackage(candidates, request.getStoreCode(), "");
        VerifyResponse response = new VerifyResponse();
        response.setVerifyBatchId(factsPackage.getVerifyBatchId());
        response.setItems(factsPackage.getItems());
        response.setExcluded(factsPackage.getExcluded());
        List<String> unknownIds = new ArrayList<>();
        for (FactItem item : factsPackage.getItems()) {
            if (FactStatusEnum.UNKNOWN.getCode().equals(item.getStatus())) {
                unknownIds.add(item.getSourceId());
            }
        }
        response.setUnknownIds(unknownIds);
        response.setPartial(!unknownIds.isEmpty());
        response.setCostMs(System.currentTimeMillis() - begin);
        return response;
    }

    private boolean isExcluded(FactsPackage factsPackage, String sourceId) {
        for (ExcludedItem item : factsPackage.getExcluded()) {
            if (item.getSourceId().equals(sourceId)) {
                return true;
            }
        }
        return false;
    }

    private void exclude(FactsPackage factsPackage, Candidate candidate, ExcludeReasonEnum reason) {
        factsPackage.addExcluded(new ExcludedItem(
                candidate.getSourceId(), candidate.getSourceType(), reason.getCode(), reason.getDesc()));
    }

    private void addForbiddenTopic(FactsPackage factsPackage, String topic) {
        if (!factsPackage.getForbiddenTopics().contains(topic)) {
            factsPackage.getForbiddenTopics().add(topic);
        }
    }

    private int countAlive(List<FactItem> items) {
        int alive = 0;
        for (FactItem item : items) {
            if (item.getFields() != null && !item.getFields().isEmpty()) {
                alive++;
            }
        }
        return alive;
    }

    private List<String> ids(List<Candidate> candidates) {
        List<String> ids = new ArrayList<>(candidates.size());
        for (Candidate candidate : candidates) {
            ids.add(candidate.getSourceId());
        }
        return ids;
    }

    private String newBatchId() {
        return "vb-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    /**
     * answer_ground 渲染：唯一事实来源文本（锁定段）
     * 治理层数值溯源、Dify 生成均以此为唯一依据
     */
    private String renderAnswerGround(List<FactItem> items) {
        StringBuilder sb = new StringBuilder();
        for (FactItem item : items) {
            if (item.getFields() == null || item.getFields().isEmpty()) {
                continue;
            }
            Map<String, String> fields = item.getFields();
            if ("ACTIVITY".equals(item.getSourceType())) {
                sb.append("- 活动[").append(item.getSourceId()).append("] ")
                        .append(fields.getOrDefault("title", ""));
                String phase = fields.getOrDefault("activity_phase", "");
                if ("ONGOING".equals(phase)) {
                    sb.append("（进行中");
                } else if ("UPCOMING".equals(phase)) {
                    sb.append("（未开始，").append(fields.getOrDefault("activity_start", "")).append("开始");
                } else {
                    sb.append("（");
                }
                if (fields.containsKey("activity_end") && !fields.get("activity_end").isEmpty()) {
                    sb.append("，截止").append(fields.get("activity_end"));
                }
                sb.append("）");
                String desc = fields.get("activity_desc");
                if (desc != null && !desc.isEmpty()) {
                    sb.append("：").append(desc);
                }
                sb.append("\n");
            } else {
                sb.append("- 商品[").append(item.getSourceId()).append("] ")
                        .append(fields.getOrDefault("title", ""));
                if (!fields.getOrDefault("brand", "").isEmpty()) {
                    sb.append("（").append(fields.get("brand")).append("）");
                }
                if (fields.containsKey("price")) {
                    sb.append("：价格").append(fields.get("price")).append("元");
                }
                String quantity = fields.get("stock_quantity");
                if (quantity != null) {
                    sb.append("，").append("0".equals(quantity) ? "本店无货需调货" : "本店有货");
                }
                sb.append("\n");
            }
        }
        return sb.toString();
    }
}
