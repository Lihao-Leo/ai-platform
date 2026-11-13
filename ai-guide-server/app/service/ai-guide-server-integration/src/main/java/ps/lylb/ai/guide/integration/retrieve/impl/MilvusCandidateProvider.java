package ps.lylb.ai.guide.integration.retrieve.impl;

import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.SearchResults;
import io.milvus.param.ConnectParam;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.dml.SearchParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ps.lylb.ai.guide.integration.config.MilvusProperties;
import ps.lylb.ai.guide.integration.embedding.EmbeddingClient;
import ps.lylb.ai.guide.integration.retrieve.CandidateProvider;
import ps.lylb.ai.guide.model.retrieve.Candidate;
import ps.lylb.ai.guide.model.retrieve.RetrievalQuery;

import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Milvus 向量召回通道（真实实现，guide.mock.milvus=false 时启用）
 * 集合 schema v2 约定：id(VARCHAR 主键)/source_type(VARCHAR 分区)/store_scope(VARCHAR)/status(VARCHAR)
 *                     /brand_id(VARCHAR)/category_path(VARCHAR)/snippet(VARCHAR)/embedding(FLOAT_VECTOR, IP, HNSW)
 * 标量过滤（v2，milvus.scalar-filter-enabled=true 时启用）：store_scope in ["*",门店] + status 剔除明确无效项
 *   ——R3 豁免边界①：保守过滤只剔 OFF_SALE/ENDED 等明确无效，UPCOMING 等有效知识不可误杀，最终以 L3.5 回源核验为准
 * 语义通道依赖 Embedding 服务；Embedding 不可用时抛异常由 RetrievalService 退化为 ES 单路
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "guide.mock.milvus", havingValue = "false", matchIfMissing = true)
public class MilvusCandidateProvider implements CandidateProvider {

    @Resource
    private MilvusProperties milvusProperties;

    @Resource
    private EmbeddingClient embeddingClient;

    private volatile MilvusServiceClient client;

    private MilvusServiceClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    ConnectParam connectParam = ConnectParam.newBuilder()
                            .withHost(milvusProperties.getHost())
                            .withPort(milvusProperties.getPort())
                            .build();
                    this.client = new MilvusServiceClient(connectParam);
                }
            }
        }
        return client;
    }

    @Override
    public String channel() {
        return "MILVUS";
    }

    @Override
    public List<Candidate> retrieve(RetrievalQuery query) {
        // L2 归一化与灌数侧（init_milvus.py / 知识生产线）同口径：IP 度量下等价余弦
        List<Float> vector = l2Normalize(embeddingClient.embed(query.getRewrittenQuery()));
        List<String> outputFields = Arrays.asList("source_type", "snippet");
        String filterExpr = buildFilterExpr(query);
        // 搜索参数与集合索引类型配套：默认 HNSW 用 ef（nprobe 为 IVF 参数，对 HNSW 无效）；
        // IVF_SQ8 等量化索引经 milvus.search-params 原始覆盖（如 {"nprobe":32}）
        String raw = milvusProperties.getSearchParams();
        String paramsJson = (raw != null && !raw.trim().isEmpty())
                ? raw.trim()
                : "{\"ef\":" + Math.max(milvusProperties.getSearchEf(), query.getMilvusTopN()) + "}";
        SearchParam.Builder paramBuilder = SearchParam.newBuilder()
                .withCollectionName(milvusProperties.getCollection())
                .withMetricType(MetricType.IP)
                .withTopK(Math.max(query.getMilvusTopN(), 1))
                .withVectors(Collections.singletonList(vector))
                .withVectorFieldName("embedding")
                .withExpr(filterExpr)
                .withOutFields(outputFields)
                .withParams(paramsJson);
        // v2：分区裁剪（配置了分区名且标量过滤开启时生效）
        List<String> partitions = parsePartitions();
        if (!partitions.isEmpty()) {
            paramBuilder.withPartitionNames(partitions);
        }
        SearchParam searchParam = paramBuilder.build();
        R<SearchResults> response = client().search(searchParam);
        if (response.getStatus() != R.Status.Success.getCode()) {
            log.error("Milvus检索失败: {}", response.getMessage());
            return new ArrayList<>();
        }
        List<Candidate> candidates = new ArrayList<>();
        SearchResults results = response.getData();
        // 主键 id 不在 output_fields：从结果 ids 段读取，scores 与顺序对齐
        io.milvus.grpc.IDs ids = results.getResults().getIds();
        if (ids == null || !ids.hasStrId() || ids.getStrId().getDataCount() == 0) {
            log.debug("Milvus召回: query=\"{}\", hits=0", query.getRewrittenQuery());
            return candidates;
        }
        io.milvus.grpc.StringArray idArray = ids.getStrId();
        for (int j = 0; j < idArray.getDataCount(); j++) {
            float score = results.getResults().getScores(j);
            candidates.add(Candidate.builder()
                    .sourceId(idArray.getData(j))
                    .sourceType("SKU")
                    .score((double) score)
                    .snippet("")
                    .build());
        }
        // source_type/snippet 从同批次输出字段补齐
        fillOutputFields(results, candidates);
        log.debug("Milvus召回: query=\"{}\", hits={}", query.getRewrittenQuery(), candidates.size());
        return candidates;
    }

    private String buildFilterExpr(RetrievalQuery query) {
        StringBuilder expr = new StringBuilder();
        List<String> conditions = new ArrayList<>();
        if (query.getExcludeIds() != null && !query.getExcludeIds().isEmpty()) {
            conditions.add("id not in [" + String.join(",", quoteAll(query.getExcludeIds())) + "]");
        }
        // v2 标量过滤（需 milvus.scalar-filter-enabled=true，且集合按 v2 schema 重建后开启）
        if (milvusProperties.isScalarFilterEnabled()) {
            if (query.getStoreCode() != null && !query.getStoreCode().isEmpty()) {
                // 门店范围精确匹配（"*" 为全店通用），规避子串误匹配
                conditions.add("store_scope in [" + String.join(",",
                        quoteAll(Arrays.asList("*", query.getStoreCode()))) + "]");
            }
            // R3 豁免边界①：仅保守剔除明确无效项（下架/已结束）；UPCOMING 等有效知识不误杀，交 L3.5 核验
            conditions.add("status not in [\"OFF_SALE\", \"ENDED\"]");
        }
        if (!conditions.isEmpty()) {
            expr.append(String.join(" and ", conditions));
        }
        return expr.toString();
    }

    private List<String> parsePartitions() {
        if (!milvusProperties.isScalarFilterEnabled()
                || milvusProperties.getPartitionNames() == null
                || milvusProperties.getPartitionNames().trim().isEmpty()) {
            return Collections.emptyList();
        }
        List<String> parts = new ArrayList<>();
        for (String p : milvusProperties.getPartitionNames().split(",")) {
            if (!p.trim().isEmpty()) {
                parts.add(p.trim());
            }
        }
        return parts;
    }

    /** L2 归一化：已归一化向量重复归一化为幂等，无副作用 */
    private List<Float> l2Normalize(List<Float> v) {
        if (v == null || v.isEmpty()) {
            return v;
        }
        double norm = 0.0;
        for (float x : v) {
            norm += (double) x * x;
        }
        norm = Math.sqrt(norm);
        if (norm <= 1e-12) {
            return v;
        }
        List<Float> out = new ArrayList<>(v.size());
        for (float x : v) {
            out.add((float) (x / norm));
        }
        return out;
    }

    private List<String> quoteAll(List<String> ids) {
        List<String> quoted = new ArrayList<>(ids.size());
        for (String id : ids) {
            quoted.add("\"" + id.replace("\"", "") + "\"");
        }
        return quoted;
    }

    private void fillOutputFields(SearchResults results, List<Candidate> candidates) {
        for (int i = 0; i < results.getResults().getFieldsDataCount(); i++) {
            io.milvus.grpc.FieldData fieldData = results.getResults().getFieldsData(i);
            if ("source_type".equals(fieldData.getFieldName())) {
                io.milvus.grpc.StringArray stringArray = fieldData.getScalars().getStringData();
                for (int j = 0; j < stringArray.getDataCount() && j < candidates.size(); j++) {
                    candidates.get(j).setSourceType(stringArray.getData(j));
                }
            } else if ("snippet".equals(fieldData.getFieldName())) {
                io.milvus.grpc.StringArray stringArray = fieldData.getScalars().getStringData();
                for (int j = 0; j < stringArray.getDataCount() && j < candidates.size(); j++) {
                    candidates.get(j).setSnippet(stringArray.getData(j));
                }
            }
        }
    }

    @PreDestroy
    public void close() {
        if (client != null) {
            client.close();
        }
    }
}
