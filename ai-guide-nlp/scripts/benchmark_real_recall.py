#!/usr/bin/env python3
"""真实数据召回测试：用 bge-m3 真实编码的仿真商品语料测 recall，替代随机向量最坏工况

目的（2026-09-26）：
  1. 随机 1024 维向量无簇结构，是 ANN 最坏情况（HNSW ef=128 仅 0.41）；真实嵌入有语义簇，
     本脚本用模板组合生成仿真商品/活动文案，bge-m3 真实编码，用口语化查询测真实召回。
  2. ef/nprobe 扫描：若 recall 不随 ef 变化，说明搜索参数在该服务端版本未生效（诊断 0.41 反常低于 SQ8 的疑点）。
  3. 打印服务端版本，确认参数键名适配。

用法（ai-guide-nlp 下）：
  .venv/bin/python scripts/benchmark_real_recall.py [--num 20000]
预计耗时：嵌入 2w 条约 3~6 分钟（Ollama M 芯片）+ HNSW/SQ8 构建 <2 分钟 + 检索秒级。
"""
import argparse
import os
import sys
import time
import urllib.request
import warnings

try:
    from pymilvus.exceptions import PyMilvusDeprecationWarning
    warnings.filterwarnings("ignore", category=PyMilvusDeprecationWarning)
except ImportError:
    warnings.filterwarnings("ignore", message=".*ORM-style PyMilvus API.*")

import numpy as np
from pymilvus import (
    Collection, CollectionSchema, DataType, FieldSchema, connections, utility,
)

sys.path.insert(0, os.path.join(os.path.dirname(__file__)))
from init_milvus import encode_ollama, OLLAMA_MODEL  # noqa: E402  复用 Ollama 编码（L2 归一化）
from app.config import MILVUS_URI  # noqa: E402

BRANDS = ["禾晏", "澄瑜", "菀清", "甯芙", "湑禾", "莞宁", "澧兰", "莘野", "晏芷", "菡萏", "湑芳", "澹雅", "甯馨", "素研", "沁芳", "澜汐", "雪漾", "芸朵", "蓝溪", "木白"]
CATEGORIES = ["面霜", "精华", "防晒乳", "洗面奶", "爽肤水", "洁面", "眼霜", "面膜",
              "乳液", "身体乳", "护手霜", "洗发水", "护发素", "沐浴露", "润唇膏", "防晒喷雾"]
ATTRS = ["保湿补水", "美白亮肤", "控油净颜", "舒缓修护", "紧致抗皱", "温和滋润",
         "清爽不油腻", "敏感肌可用", "熬夜急救", "提亮肤色", "深层清洁", "锁水保湿"]
SPECS = ["50g", "30ml", "100g", "200ml", "120ml", "15g", "75ml", "150ml", "60粒", "80片"]
PEOPLE = ["", "敏感肌", "干皮", "油皮", "混合肌", "孕妈可用", "男士", "儿童"]

QUERY_TPL = [
    "求推荐一款{attr}的{cat}",
    "{attr}的{cat}哪个牌子好",
    "有没有适合{people}的{cat}",
    "{brand}的{cat}怎么样",
    "想要{attr}效果好的{cat}",
    "帮我看看{attr}{cat}",
]


def gen_corpus(n, rng):
    """模板组合生成 n 条仿真文案（同 init_milvus 样例风格）"""
    seen, rows = set(), []
    while len(rows) < n:
        b = rng.choice(BRANDS); c = rng.choice(CATEGORIES)
        a = rng.choice(ATTRS); s = rng.choice(SPECS); p = rng.choice(PEOPLE)
        text = f"{a}{c} {s} {b} {c} {a}"
        if p:
            text += f" {p}适用"
        if text in seen:
            continue
        seen.add(text)
        rows.append(text)
    return rows


def gen_queries(k, corpus, rng):
    """从语料抽 k 条生成口语化查询（模板变体），返回 (query 文本, 对应语料索引)"""
    out = []
    for idx in rng.choice(len(corpus), size=k, replace=False):
        # 解析回字段（生成格式：attr+cat 开头）
        text = corpus[idx]
        for c in CATEGORIES:
            if c in text:
                cat = c
                break
        attr = next((a for a in ATTRS if text.startswith(a)), "保湿补水")
        brand = next((b for b in BRANDS if b in text), "")
        tpl = QUERY_TPL[rng.integers(0, len(QUERY_TPL))]
        q = tpl.format(attr=attr, cat=cat, brand=brand, people="干皮")
        out.append((q, idx))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--num", type=int, default=20000, help="语料条数（2w 约 3~6 分钟嵌入）")
    ap.add_argument("--collection", default="bench_real_recall")
    ap.add_argument("--keep", action="store_true")
    args = ap.parse_args()

    rng = np.random.default_rng(2026)
    corpus = gen_corpus(args.num, rng)
    queries = gen_queries(50, corpus, rng)
    print(f"语料 {len(corpus)} 条，查询 {len(queries)} 条（模型 {OLLAMA_MODEL}）")

    connections.connect(uri=MILVUS_URI)
    try:
        print(f"Milvus server version: {utility.get_server_version()}")
    except Exception as e:
        print(f"(版本获取失败: {e})")

    t0 = time.time()
    import hashlib
    cache_key = hashlib.md5(f"{OLLAMA_MODEL}|{args.num}|v2".encode()).hexdigest()[:10]
    cache_file = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                              f".bench_real_cache_{cache_key}.npz")
    if os.path.exists(cache_file):
        z = np.load(cache_file, allow_pickle=False)
        corpus_vecs, query_vecs = z["corpus"], z["queries"]
        print(f"嵌入缓存命中: {cache_file}（跳过 {time.time() - t0:.0f}s 嵌入）")
    else:
        def encode_all(texts, batch=32):
            """自适应分批：Ollama 批量上限不定（256 会 400），被拒自动减半"""
            out, i, done = [], 0, 0
            while i < len(texts):
                b = min(batch, len(texts) - i)
                try:
                    out.append(encode_ollama(texts[i:i + b]))
                    i += b
                    done += b
                    if done % 2000 < b:
                        print(f"  嵌入进度 {done}/{len(texts)}（batch={b}）")
                except RuntimeError as e:
                    if b > 1:
                        print(f"  (batch={b} 被拒：{str(e)[:90]}；自动减半重试)")
                        batch = max(1, b // 2)
                    else:
                        raise
            return np.vstack(out)
        corpus_vecs = encode_all(corpus)
        query_vecs = encode_all([q for q, _ in queries])
        np.savez_compressed(cache_file, corpus=corpus_vecs, queries=query_vecs)
    dim = int(corpus_vecs.shape[1])
    print(f"向量就绪: dim={dim}, 耗时 {time.time() - t0:.0f}s")

    name = args.collection
    if utility.has_collection(name):
        Collection(name).drop()
    fields = [
        FieldSchema("id", DataType.INT64, is_primary=True),
        FieldSchema("snippet", DataType.VARCHAR, max_length=1024),
        FieldSchema("embedding", DataType.FLOAT_VECTOR, dim=dim),
    ]
    col = Collection(name, CollectionSchema(fields))
    for i in range(0, len(corpus), 2000):
        j = min(i + 2000, len(corpus))
        col.insert([list(range(i, j)), corpus[i:j], [v.tolist() for v in corpus_vecs[i:j]]])
    col.flush()

    # 客户端精确真值（全量矩阵，2w 行秒级）
    def gt_top10(qv):
        return set(np.argpartition(corpus_vecs @ qv, -10)[-10:].tolist())

    def sweep(index_params, param_key, param_vals, label):
        t0 = time.time()
        # Milvus 2.6：drop_index 前必须 release，否则 code=1100
        try:
            col.release()
        except Exception:
            pass
        col.drop_index()
        col.create_index("embedding", index_params)
        col.load()
        print(f"\n[{label}] 索引构建 {time.time() - t0:.0f}s（{index_params}）")
        for pv in param_vals:
            hits10, times = [], []
            for i in range(len(queries)):
                t1 = time.time()
                res = col.search(data=[query_vecs[i].tolist()], anns_field="embedding",
                                 param={"metric_type": "IP", "params": {param_key: pv}},
                                 limit=10, output_fields=["snippet"])
                times.append((time.time() - t1) * 1000)
                hits10.append({int(h.id) for h in res[0]})
            recalls = [len(hits10[i] & gt_top10(query_vecs[i])) / 10 for i in range(len(queries))]
            times.sort()
            print(f"  {param_key}={pv:>4}: recall@10={np.mean(recalls):.3f}  "
                  f"P50={times[len(times)//2]:.1f}ms P95={times[int(len(times)*0.95)]:.1f}ms")
        # 参数是否生效判读：recall 随参数单调上升即生效
        return

    sweep({"metric_type": "IP", "index_type": "HNSW", "params": {"M": 16, "efConstruction": 200}},
          "ef", [64, 128, 256], "HNSW")
    sweep({"metric_type": "IP", "index_type": "IVF_SQ8", "params": {"nlist": 256}},
          "nprobe", [16, 32, 64], "IVF_SQ8")

    print("\n判读：真实语料下 recall@10 应显著高于随机向量；ef/nprobe 增大 recall 应单调上升（不升=参数未生效需查版本）。")
    if not args.keep:
        col.drop()
        print("cleaned up", name)
    connections.disconnect("default")


if __name__ == "__main__":
    main()
