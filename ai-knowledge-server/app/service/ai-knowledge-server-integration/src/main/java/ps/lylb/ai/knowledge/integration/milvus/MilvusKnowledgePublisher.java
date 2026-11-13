package ps.lylb.ai.knowledge.integration.milvus;

import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.DataType;
import io.milvus.grpc.MutationResult;
import io.milvus.param.ConnectParam;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.collection.FieldType;
import io.milvus.param.dml.DeleteParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.UpsertParam;
import io.milvus.param.index.CreateIndexParam;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ps.lylb.ai.knowledge.integration.config.MilvusProperties;
import ps.lylb.ai.knowledge.util.BusinessException;

import javax.annotation.PreDestroy;
import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/**
 * Milvus 知识发布器（知识生产线 → 自建检索栈双写）
 * 行粒度 = 主体（sourceId）：embedding = 该主体各 chunk 向量的 L2 归一化均值，snippet = chunks 文本拼接
 * ——guide-server L3.5 直接以返回的 id 作为主体 ID 核验（R2/R4 契约零破坏）
 * schema 对齐 init_milvus.py v2：id/source_type/store_scope/status/brand_id/category_path/snippet/embedding(IP)
 * 失败容错：由调用方 catch（不阻断 Dify 主流程）
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "milvus.enabled", havingValue = "true", matchIfMissing = false)
public class MilvusKnowledgePublisher {

    /** Milvus 待发布主体：chunk 文本与标量 */
    @Data
    @Builder
    public static class SourceDoc {
        private String sourceId;
        /** 分区路由与 source_type 字段值：SKU/ACTIVITY */
        private String sourceType;
        private String storeScope;
        private String status;
        private String brandId;
        private String categoryPath;
        /** 该主体全部 chunk 文本（≥1 条） */
        private List<String> chunkTexts;
    }

    @Resource
    private MilvusProperties milvusProperties;

    @Resource
    private ps.lylb.ai.knowledge.integration.embedding.EmbeddingClient embeddingClient;

    private volatile MilvusServiceClient client;

    private MilvusServiceClient client() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    client = new MilvusServiceClient(
                            ConnectParam.newBuilder().withUri(milvusProperties.getUri()).build());
                }
            }
        }
        return client;
    }

    /**
     * 批量发布（upsert 主体行，分区按 sourceType 路由）
     */
    public void publishSources(List<SourceDoc> docs) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        // 批量 embed：全量 chunk 文本一次编码，再按主体切分聚合
        List<String> allTexts = new ArrayList<>();
        List<int[]> ranges = new ArrayList<>();
        for (SourceDoc doc : docs) {
            int start = allTexts.size();
            allTexts.addAll(doc.getChunkTexts());
            ranges.add(new int[]{start, allTexts.size()});
        }
        List<double[]> allVectors = embeddingClient.embedBatch(allTexts);

        int succeeded = 0;
        // 按分区分组批量 upsert（每批 200 主体一次 gRPC，176k 主体从小时级降到分钟级）
        Map<String, List<Integer>> partitionBatches = new LinkedHashMap<>();
        List<String> mergedSnippets = new ArrayList<>(docs.size());
        List<List<Float>> mergedVectors = new ArrayList<>(docs.size());
        for (int d = 0; d < docs.size(); d++) {
            SourceDoc doc = docs.get(d);
            int[] range = ranges.get(d);
            List<double[]> chunkVectors = allVectors.subList(range[0], range[1]);
            double[] merged = mergeVectors(chunkVectors);
            List<Float> vector = new ArrayList<>(merged.length);
            for (double v : merged) {
                vector.add((float) v);
            }
            String partition = routePartition(doc.getSourceType(), doc.getSourceId());
            partitionBatches.computeIfAbsent(partition, k -> new ArrayList<>()).add(d);
            mergedSnippets.add(String.join("\n", doc.getChunkTexts()));
            mergedVectors.add(vector);
        }
        final int BATCH = 200;
        for (Map.Entry<String, List<Integer>> entry : partitionBatches.entrySet()) {
            String partition = entry.getKey();
            List<Integer> docIdx = entry.getValue();
            for (int from = 0; from < docIdx.size(); from += BATCH) {
                List<Integer> slice = docIdx.subList(from, Math.min(from + BATCH, docIdx.size()));
                try {
                    upsertBatch(partition, slice, docs, mergedSnippets, mergedVectors);
                    succeeded += slice.size();
                } catch (Exception e) {
                    log.error("Milvus批量upsert失败(不阻断主流程): partition={}, size={}, {}",
                            partition, slice.size(), e.getMessage());
                }
            }
        }
                log.info("Milvus发布完成: total={}, succeeded={}", docs.size(), succeeded);
    }

    /**
     * 删除主体行（孤儿清理联动）
     */
    public void deleteSource(String sourceId, String sourceType) {
        try {
            String partition = routePartition(sourceType, sourceId);
            DeleteParam deleteParam = DeleteParam.newBuilder()
                    .withCollectionName(milvusProperties.getCollection())
                    .withPartitionName(partition)
                    .withExpr("id == \"" + sourceId.replace("\"", "") + "\"")
                    .build();
            R<MutationResult> response = client().delete(deleteParam);
            if (response.getStatus() != R.Status.Success.getCode()) {
                log.warn("Milvus删除失败: source={}, {}", sourceId, response.getMessage());
            }
        } catch (Exception e) {
            log.error("Milvus删除异常: source={}, {}", sourceId, e.getMessage());
        }
    }

    /**
     * 集合自检与自动建表（幂等）：发布前调用一次；集合存在且字段齐备则跳过
     */
    public void ensureCollection(int dim) {
        R<Boolean> has = client().hasCollection(
                io.milvus.param.collection.HasCollectionParam.newBuilder()
                        .withCollectionName(milvusProperties.getCollection()).build());
        if (Boolean.TRUE.equals(has.getData())) {
            return;
        }
        log.info("Milvus集合不存在，自动创建: collection={}, dim={}", milvusProperties.getCollection(), dim);
        FieldType id = FieldType.newBuilder()
                .withName("id").withDataType(DataType.VarChar).withMaxLength(64).withPrimaryKey(true).build();
        FieldType sourceType = FieldType.newBuilder()
                .withName("source_type").withDataType(DataType.VarChar).withMaxLength(16).build();
        FieldType storeScope = FieldType.newBuilder()
                .withName("store_scope").withDataType(DataType.VarChar).withMaxLength(256).build();
        FieldType status = FieldType.newBuilder()
                .withName("status").withDataType(DataType.VarChar).withMaxLength(16).build();
        FieldType brandId = FieldType.newBuilder()
                .withName("brand_id").withDataType(DataType.VarChar).withMaxLength(64).build();
        FieldType categoryPath = FieldType.newBuilder()
                .withName("category_path").withDataType(DataType.VarChar).withMaxLength(128).build();
        FieldType snippet = FieldType.newBuilder()
                .withName("snippet").withDataType(DataType.VarChar).withMaxLength(1024).build();
        FieldType embedding = FieldType.newBuilder()
                .withName("embedding").withDataType(DataType.FloatVector).withDimension(dim).build();
        io.milvus.param.collection.CreateCollectionParam createParam =
                io.milvus.param.collection.CreateCollectionParam.newBuilder()
                        .withCollectionName(milvusProperties.getCollection())
                        .withFieldTypes(Arrays.asList(id, sourceType, storeScope, status, brandId, categoryPath, snippet, embedding))
                        .build();
        R<io.milvus.param.RpcStatus> created = client().createCollection(createParam);
        if (created.getStatus() != R.Status.Success.getCode()) {
            throw new BusinessException("Milvus建集合失败: " + created.getMessage());
        }
        CreateIndexParam indexParam = CreateIndexParam.newBuilder()
                .withCollectionName(milvusProperties.getCollection())
                .withFieldName("embedding")
                .withIndexType(io.milvus.param.IndexType.HNSW)
                .withMetricType(MetricType.IP)
                .withExtraParam("{\"M\":16,\"efConstruction\":200}")
                .build();
        client().createIndex(indexParam);
        client().loadCollection(io.milvus.param.collection.LoadCollectionParam.newBuilder()
                .withCollectionName(milvusProperties.getCollection()).build());
    }

    private void upsertBatch(String partition, List<Integer> docIdx,
                             List<SourceDoc> docs, List<String> snippets, List<List<Float>> vectors) {
        List<String> ids = new ArrayList<>(docIdx.size());
        List<String> types = new ArrayList<>(docIdx.size());
        List<String> scopes = new ArrayList<>(docIdx.size());
        List<String> statuses = new ArrayList<>(docIdx.size());
        List<String> brands = new ArrayList<>(docIdx.size());
        List<String> categories = new ArrayList<>(docIdx.size());
        List<String> snippetsOut = new ArrayList<>(docIdx.size());
        List<List<Float>> embeds = new ArrayList<>(docIdx.size());
        for (int i = 0; i < docIdx.size(); i++) {
            SourceDoc doc = docs.get(docIdx.get(i));
            ids.add(doc.getSourceId());
            types.add(doc.getSourceType());
            String scope = doc.getStoreScope() == null ? "*" : doc.getStoreScope();
            scopes.add(scope.length() > 200 ? "*" : scope);   // 超长CSV置*，核验兜底正确性
            statuses.add(trunc(doc.getStatus(), 16));
            brands.add(trunc(doc.getBrandId(), 64));
            categories.add(trunc(doc.getCategoryPath(), 128));
            String snippet = snippets.get(docIdx.get(i));
            snippetsOut.add(truncate(snippet, 900));
            embeds.add(vectors.get(docIdx.get(i)));
        }
        List<InsertParam.Field> fields = new ArrayList<>(8);
        fields.add(new InsertParam.Field("id", ids));
        fields.add(new InsertParam.Field("source_type", types));
        fields.add(new InsertParam.Field("store_scope", scopes));
        fields.add(new InsertParam.Field("status", statuses));
        fields.add(new InsertParam.Field("brand_id", brands));
        fields.add(new InsertParam.Field("category_path", categories));
        fields.add(new InsertParam.Field("snippet", snippetsOut));
        fields.add(new InsertParam.Field("embedding", embeds));
        UpsertParam upsertParam = UpsertParam.newBuilder()
                .withCollectionName(milvusProperties.getCollection())
                .withPartitionName(partition)
                .withFields(fields)
                .build();
        R<MutationResult> response = client().upsert(upsertParam);
        if (response.getStatus() != R.Status.Success.getCode()) {
            throw new BusinessException("Milvus 批量upsert 失败: " + response.getMessage());
        }
    }

    /**
     * chunk 向量聚合：均值 + L2 归一化
     */
    private String trunc(String v, int max) {
        if (v == null) { return ""; }
        return v.length() <= max ? v : v.substring(0, max);
    }

    private double[] mergeVectors(List<double[]> vectors) {
        int dim = vectors.get(0).length;
        double[] merged = new double[dim];
        for (double[] vector : vectors) {
            for (int i = 0; i < dim; i++) {
                merged[i] += vector[i];
            }
        }
        double norm = 0;
        for (int i = 0; i < dim; i++) {
            norm += merged[i] * merged[i];
        }
        norm = Math.sqrt(norm);
        if (norm > 0) {
            for (int i = 0; i < dim; i++) {
                merged[i] /= norm;
            }
        }
        return merged;
    }

    /**
     * 分区路由：source_type=ACTIVITY（或 sourceId 以 A 开头）→ ACTIVITY 分区，否则 SKU
     */
    private String routePartition(String sourceType, String sourceId) {
        if ("ACTIVITY".equalsIgnoreCase(sourceType)
                || (sourceId != null && sourceId.toUpperCase().startsWith("A")
                && !sourceId.toUpperCase().startsWith("AR"))) {
            return milvusProperties.getActivityPartition();
        }
        return milvusProperties.getSkuPartition();
    }

    /**
     * store_scope 安全化：超长（门店 CSV 全量拼接）标量过滤价值趋零，置 "*" 放弃精确过滤；
     * 最终可售性以 L3.5 回源核验为准（R4），不让超长数据破坏 upsert
     */
    private String safeStoreScope(String storeScope) {
        if (!StringUtils.hasText(storeScope)) {
            return "*";
        }
        return storeScope.length() > 200 ? "*" : storeScope;
    }

    private String truncate(String text, int max) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    @PreDestroy
    public void close() {
        if (client != null) {
            client.close();
        }
    }
}
