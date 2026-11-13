#!/usr/bin/env python3
"""Milvus 初始化 v2：百万级容量演进版（建 collection + 分区 + 样例数据真实向量灌入）

v2 相对 v1 的变化（对齐《AI 导购助手平台架构设计方案》知识对象元数据与 R3 豁免条款）：
  1. schema 增加过滤专用标量字段：store_scope / status / brand_id / category_path
     —— 均为 R3"半静态层"字段，仅作检索期保守粗过滤，禁止进入可生成文本，最终有效性以 L3.5 回源核验为准
  2. 按 source_type 建经典分区（SKU / ACTIVITY），检索可做分区裁剪；知识生产线接管后扩展 product/promotion/faq 分区
  3. HNSW 参数升级：M=8→16，efConstruction=64→200（百万级召回率关键参数）；搜索参数用 ef（v1 的 nprobe 是 IVF 参数，对 HNSW 无效）
  4. embedding 后端默认本地 Ollama bge-m3（1024 维，与生产 text-embedding-v4 同维度档，基准可直接外推）；
     也可 --backend st 回退 sentence-transformers bge-small-zh（512 维本地小档）
  5. 容量口径：本 schema 支撑单集合 100w 向量（standalone，Docker VM 内存 >=12GB@1024 维或 >=8GB@512 维）；
     300w+ 需迁移分布式 3 节点（详见设计文档"向量层容量演进"一节）

同源原则：灌数与查询必须同一 embedding 模型（本地全链路=bge-m3，生产全链路=text-embedding-v4，禁止混用）。
向量统一做 L2 归一化（IP 度量下等价余弦），与 Java 查询侧同口径。
样例数据与 ai-guide-server MockFactDataHolder 同源（10 SKU + 3 活动）。
"""
import json
import os
import sys
import urllib.request
import warnings

# ORM API 在 pymilvus 2.5+/3.x 标记废弃（3.1 移除）；当前服务端与 Java SDK 2.3.4 配套，ORM 仍为兼容 API，
# 迁移 MilvusClient 随服务端升级（待确认 #13）一起做
try:
    from pymilvus.exceptions import PyMilvusDeprecationWarning
    warnings.filterwarnings("ignore", category=PyMilvusDeprecationWarning)
except ImportError:
    warnings.filterwarnings("ignore", message=".*ORM-style PyMilvus API.*")

import numpy as np
from pymilvus import (
    Collection, CollectionSchema, DataType, FieldSchema, connections, utility,
)

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))

from app.config import MILVUS_URI, MILVUS_COLLECTION

# ---- embedding 后端（默认 Ollama bge-m3；EMBED_BACKEND=st 回退 sentence-transformers）----
EMBED_BACKEND = os.getenv("EMBED_BACKEND", "ollama")
OLLAMA_URL = os.getenv("OLLAMA_URL", "http://127.0.0.1:11434")
OLLAMA_MODEL = os.getenv("OLLAMA_MODEL", "bge-m3")

# 与 ai-guide-server MockFactDataHolder 同源的样例（静态描述文本，R3：动态事实不入索引）
# 字段：id, source_type, store_scope, status, brand_id, category_path, snippet
SAMPLE_DOCS = [
    ("P001", "SKU", "*", "ON_SALE", "泊蕊", "面霜", "焕活保湿面霜 50g 泊蕊 面霜 保湿补水"),
    ("P002", "SKU", "*", "ON_SALE", "皓研", "精华", "焕白亮肤精华 30ml 皓研 精华 美白亮肤"),
    ("P003", "SKU", "*", "OFF_SALE", "澄研", "防晒", "清透防晒乳 SPF50 澄研 防晒 清透"),
    ("P004", "SKU", "*", "ON_SALE", "素漾", "洗面奶", "氨基酸洁面乳 120g 素漾 洗面奶 温和洁面"),
    ("P005", "SKU", "*", "ON_SALE", "泉研", "爽肤水", "舒缓保湿化妆水 200ml 泉研 爽肤水 保湿舒缓"),
    ("P006", "SKU", "*", "ON_SALE", "康芙", "洁面", "控油净颜洁面 100g 康芙 洁面 控油"),
    ("P007", "SKU", "S002", "ON_SALE", "泊蕊", "面霜", "宝贝滋养面霜 40g 泊蕊 面霜 儿童滋润"),
    ("P008", "SKU", "*", "ON_SALE", "芸朵", "保健品", "维生素C咀嚼片 60粒 芸朵 保健品 补充维生素"),
    ("P009", "SKU", "*", "ON_SALE", "星野", "纸尿裤", "婴儿纸尿裤 L码 56片 星野 纸尿裤 婴儿干爽"),
    ("P010", "SKU", "*", "ON_SALE", "澜雪", "眼霜", "紧致抗皱眼霜 15g 澜雪 眼霜 抗皱紧致"),
    ("A001", "ACTIVITY", "S001", "ONGOING", "", "促销", "满199减30 全场护肤满减活动"),
    ("A002", "ACTIVITY", "*", "UPCOMING", "", "促销", "会员日8折 会员专享折扣即将开始"),
    ("A003", "ACTIVITY", "*", "ENDED", "", "促销", "限时秒杀 爆款直降"),
]

# 经典分区（检索端 milvus.partition-names 做分区裁剪；知识生产线接管后可扩展 product/promotion/faq/cs_knowledge）
PARTITIONS = ["SKU", "ACTIVITY"]

# 百万级推荐参数：HNSW M=16 / efConstruction=200；搜索 ef 由 Java 侧 milvus.search-ef 下发（默认 64）
INDEX_PARAMS = {
    "metric_type": "IP",
    "index_type": "HNSW",
    "params": {"M": 16, "efConstruction": 200},
}


def encode_ollama(texts):
    """Ollama OpenAI 兼容 /v1/embeddings（批量）；L2 归一化与 Java 查询侧同口径
    注意：Ollama 对单次批量条数有上限（大批量会 400），调用方需自适应分批"""
    req = urllib.request.Request(
        f"{OLLAMA_URL}/v1/embeddings",
        data=json.dumps({"model": OLLAMA_MODEL, "input": texts}).encode("utf-8"),
        headers={"Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            data = json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        body = e.read().decode(errors="replace")[:200]
        raise RuntimeError(f"Ollama embeddings HTTP {e.code}: {body}") from e
    vecs = np.array([item["embedding"] for item in sorted(data["data"], key=lambda x: x["index"])],
                    dtype=np.float32)
    vecs /= np.linalg.norm(vecs, axis=1, keepdims=True)
    return vecs


def make_encoder():
    if EMBED_BACKEND == "ollama":
        probe = encode_ollama(["维度探测"])
        dim = int(probe.shape[1])
        print(f"backend=ollama model={OLLAMA_MODEL} url={OLLAMA_URL} dim={dim}")
        return encode_ollama, dim
    from app.models import holder
    holder.load()
    return (lambda texts: holder.encode(texts)), int(holder.dim)


def main():
    encode, dim = make_encoder()

    connections.connect(uri=MILVUS_URI)
    print(f"connected: {MILVUS_URI}")

    if utility.has_collection(MILVUS_COLLECTION):
        Collection(MILVUS_COLLECTION).drop()
        print(f"dropped existing collection: {MILVUS_COLLECTION}")

    fields = [
        FieldSchema("id", DataType.VARCHAR, is_primary=True, max_length=64),
        FieldSchema("source_type", DataType.VARCHAR, max_length=16),
        # ---- v2 过滤专用标量（R3 半静态层，禁止进入可生成文本）----
        FieldSchema("store_scope", DataType.VARCHAR, max_length=256),   # "*" 或 CSV 门店码
        FieldSchema("status", DataType.VARCHAR, max_length=16),         # ON_SALE/OFF_SALE；ONGOING/UPCOMING/ENDED
        FieldSchema("brand_id", DataType.VARCHAR, max_length=64),
        FieldSchema("category_path", DataType.VARCHAR, max_length=128),
        FieldSchema("snippet", DataType.VARCHAR, max_length=1024),
        FieldSchema("embedding", DataType.FLOAT_VECTOR, dim=dim),
    ]
    schema = CollectionSchema(fields, description="guide sku/activity semantic recall (v2, million-scale ready)")
    collection = Collection(MILVUS_COLLECTION, schema)

    for p in PARTITIONS:
        collection.create_partition(p)
    print(f"partitions created: {PARTITIONS}")

    # 分区写入：SKU 与 ACTIVITY 分开插
    for part in PARTITIONS:
        rows = [r for r in SAMPLE_DOCS if r[1] == part]
        ids = [r[0] for r in rows]
        source_types = [r[1] for r in rows]
        store_scopes = [r[2] for r in rows]
        statuses = [r[3] for r in rows]
        brands = [r[4] for r in rows]
        categories = [r[5] for r in rows]
        snippets = [r[6] for r in rows]
        vectors = encode(snippets)
        collection.insert(
            [ids, source_types, store_scopes, statuses, brands, categories, snippets,
             [v.tolist() for v in vectors]],
            partition_name=part,
        )

    collection.create_index("embedding", INDEX_PARAMS)
    collection.flush()
    collection.load()
    total = collection.num_entities
    print(f"inserted {total} docs into {MILVUS_COLLECTION} (HNSW M=16, efC=200, dim={dim})")
    # 100w（1_000_000）向量口径：原始 = n*dim*4B；加载态 ≈ 原始×1.08 + HNSW 图 ~130MB/百万；另计 Milvus 自身 ~3GB
    raw_mb = 1_000_000 * dim * 4 / 1024 / 1024
    print(f"容量提示：dim={dim} 时 100w 向量原始约 {raw_mb:.0f}MB，加载态约 {raw_mb * 1.08 + 130:.0f}MB，"
          f"standalone 建议预留 ≥{(raw_mb * 1.08 + 130 + 3 * 1024) / 1024:.1f}GB 内存（含 Milvus 自身约 3GB）")

    # 冒烟 1：语义检索自测（词典外口语表达，搜索参数 ef 与 Java 侧一致）
    for query in ["脸上干的起皮用什么", "推荐个美白的", "孩子穿什么"]:
        hits = collection.search(
            data=[encode([query])[0].tolist()],
            anns_field="embedding",
            param={"metric_type": "IP", "params": {"ef": 64}},
            limit=3,
            output_fields=["source_type", "snippet"],
        )
        top = [(h.entity.get("source_type"), h.entity.get("snippet"), round(h.score, 3)) for h in hits[0]]
        print(f"query=\"{query}\" -> {top}")

    # 冒烟 2：v2 标量过滤自测（与 Java 侧 milvus.scalar-filter-enabled=true 的表达式同口径）
    # S001 门店：P007(仅S002有售) 应被排除；A003(已结束)/P003(已下架) 应被 status 剔除
    expr = 'store_scope in ["*", "S001"] and status not in ["OFF_SALE", "ENDED"]'
    hits = collection.search(
        data=[encode(["推荐一款面霜"])[0].tolist()],
        anns_field="embedding",
        param={"metric_type": "IP", "params": {"ef": 64}},
        limit=10,
        expr=expr,
        output_fields=["source_type", "store_scope", "status", "snippet"],
        partition_names=["SKU"],
    )
    ids_hit = [h.id for h in hits[0]]
    print(f"scalar-filter smoke (store=S001, expr={expr}):")
    print(f"  hits={ids_hit} -> P007 excluded: {'P007' not in ids_hit}, P003 excluded: {'P003' not in ids_hit}")

    connections.disconnect("default")


if __name__ == "__main__":
    main()
