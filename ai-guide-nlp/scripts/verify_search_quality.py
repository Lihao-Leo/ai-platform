#!/usr/bin/env python3
"""检索质量验证：索引查询（ANN）vs 精确查询（客户端暴力=FLAT 等价）全面对拍

验证四件事（对 100w 库全量真值对拍，客户端需约 4.5GB 内存拉取向量矩阵）：
  1. 自检：向量范数≈1、恒等探针（库内向量反查 top1 应命中自身、distance≈1.0）
  2. ANN 召回率：HNSW(ef=64) vs 客户端精确 top10 → recall@10（100w 期望 ≥0.98）
  3. 延迟对比：ANN search vs query() 标量精确查询 vs 客户端暴力（FLAT 等价基准）
  4. 标量过滤正确性：search+expr（门店/状态）返回行零违规；过滤后召回单独统计

用法（ai-guide-nlp 下）：
  .venv/bin/python scripts/verify_search_quality.py                    # 自动探测目标集合
  .venv/bin/python scripts/verify_search_quality.py --collection guide_bench_real_million
  .venv/bin/python scripts/verify_search_quality.py --skip-gt          # 只测延迟不过拍（秒级）
"""
import argparse
import os
import sys
import time
import warnings

try:
    from pymilvus.exceptions import PyMilvusDeprecationWarning
    warnings.filterwarnings("ignore", category=PyMilvusDeprecationWarning)
except ImportError:
    warnings.filterwarnings("ignore", message=".*ORM-style PyMilvus API.*")

import numpy as np
from pymilvus import Collection, connections, utility

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from init_milvus import encode_ollama  # noqa: E402
from app.config import MILVUS_URI  # noqa: E402

TEXT_QUERIES = ["敏感肌可以用什么洗面奶", "去屑洗发水推荐一款", "熬夜后急救的精华",
                "送礼的淡香水", "洗衣服除螨的洗衣液", "儿童防蛀牙膏有吗"]


def pick_collection(args):
    if args.collection:
        return args.collection
    names = utility.list_collections()
    for pref in ("guide_bench_real_million", "guide_real_100k"):
        if pref in names:
            return pref
    cands = [n for n in names if n not in ("guide_sku_activity",)]
    return cands[0] if cands else ""


def pct(sorted_ts, q):
    return sorted_ts[min(int(len(sorted_ts) * q), len(sorted_ts) - 1)]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--collection", default="", help="目标集合（默认自动探测）")
    ap.add_argument("--nq", type=int, default=50, help="对拍查询条数")
    ap.add_argument("--k", type=int, default=10)
    ap.add_argument("--ef", type=int, default=64)
    ap.add_argument("--skip-gt", action="store_true", help="跳过全量真值对拍（只测延迟）")
    args = ap.parse_args()

    connections.connect(uri=MILVUS_URI)
    name = pick_collection(args)
    assert name, "未找到可验证的集合"
    col = Collection(name)
    col.load()
    total = col.num_entities
    print(f"目标集合: {name}（{total} 行, server {utility.get_server_version()}）")

    # ---------- 1) 全量拉取（= 真值矩阵，同时是延迟对拍的数据基础） ----------
    t0 = time.time()
    ids_list, chunks = [], []
    it = col.query_iterator(batch_size=8192, expr="id >= 0", output_fields=["id", "embedding"])
    try:
        while True:
            batch = it.next()
            if not batch:
                break
            ids_list.extend(int(r["id"]) for r in batch)
            chunks.append(np.array([r["embedding"] for r in batch], dtype=np.float32))
    finally:
        it.close()
    ids_db = np.array(ids_list, dtype=np.int64)
    mat = np.vstack(chunks)
    del chunks, ids_list
    norms = np.linalg.norm(mat, axis=1)
    print(f"[自检] 全量拉取 {mat.shape[0]} 行（{time.time() - t0:.0f}s, {mat.nbytes / 1024 ** 3:.1f}GB），"
          f"范数 min/max={norms.min():.4f}/{norms.max():.4f}（应≈1.0）")

    rng = np.random.default_rng(2026)
    q_idx = rng.choice(mat.shape[0], size=args.nq, replace=False)
    qvecs = mat[q_idx]  # 库内向量作查询（保证在分布内，可对拍真值）
    sp = {"metric_type": "IP", "params": {"ef": args.ef}}

    # 恒等探针：库内精确 top-1 反查
    ph = col.search(data=[qvecs[0].tolist()], anns_field="embedding", param=sp, limit=1)[0][0]
    print(f"[自检] 恒等探针: 查询 pk={ids_db[q_idx[0]]} -> 检索 top1 pk={ph.id}, "
          f"distance={ph.distance:.4f}（应相同且≈1.0）")

    # ---------- 2) ANN 召回率 + 延迟 ----------
    ann_times, ann_hit_sets = [], []
    for i in range(args.nq):
        t1 = time.time()
        res = col.search(data=[qvecs[i].tolist()], anns_field="embedding", param=sp, limit=args.k)
        ann_times.append((time.time() - t1) * 1000)
        ann_hit_sets.append({int(h.id) for h in res[0]})
    ann_times.sort()
    print(f"\n[ANN  ] HNSW ef={args.ef}: P50={pct(ann_times, .5):.1f}ms "
          f"P95={pct(ann_times, .95):.1f}ms P99={pct(ann_times, .99):.1f}ms")

    if not args.skip_gt:
        gt_times, recalls = [], []
        for i in range(args.nq):
            t1 = time.time()
            scores = mat @ qvecs[i]
            gt = set(ids_db[np.argpartition(scores, -args.k)[-args.k:]].tolist())  # 正 kth 取 top-k
            gt_times.append((time.time() - t1) * 1000)
            recalls.append(len(ann_hit_sets[i] & gt) / args.k)
        gt_times.sort()
        print(f"[精确 ] 客户端暴力（FLAT 等价）: P50={pct(gt_times, .5):.0f}ms "
              f"P95={pct(gt_times, .95):.0f}ms（单线程含内存带宽）")
        print(f"[对拍 ] recall@{args.k} = {np.mean(recalls):.3f}"
              f"（min={np.min(recalls):.2f}，期望 ≥0.98；低于则调大 ef）")

        # ---------- 4) 标量过滤：正确性 + 延迟 ----------
        expr = 'store_scope in ["*", "S001"] and status not in ["OFF_SALE", "ENDED"]'
        f_times, f_viol = [], 0
        for i in range(args.nq):
            t1 = time.time()
            res = col.search(data=[qvecs[i].tolist()], anns_field="embedding",
                             param=sp, limit=args.k, expr=expr,
                             output_fields=["store_scope", "status"])
            f_times.append((time.time() - t1) * 1000)
            for h in res[0]:
                if h.entity.get("store_scope") not in ("*", "S001") or h.entity.get("status") == "OFF_SALE":
                    f_viol += 1
        f_times.sort()
        print(f"[过滤 ] search+expr: P50={pct(f_times, .5):.1f}ms P95={pct(f_times, .95):.1f}ms，"
              f"违规 {f_viol} 条（应 0）")

    # ---------- 3) query() 标量精确查询延迟 ----------
    sample_brand_rows = col.query(expr='brand_id != ""', output_fields=["brand_id"], limit=1)
    brand = sample_brand_rows[0]["brand_id"] if sample_brand_rows else "泊蕊"
    q_times = []
    for _ in range(20):
        t1 = time.time()
        rows = col.query(expr=f'brand_id == "{brand}"', output_fields=["id"], limit=16384)
        q_times.append((time.time() - t1) * 1000)
    q_times.sort()
    print(f"[query] 标量精确查询 brand_id==\"{brand}\"（{len(rows)} 行）: "
          f"P50={pct(q_times, .5):.1f}ms P95={pct(q_times, .95):.1f}ms")

    # ---------- 文本查询定性看（走 Ollama，和 Java 链路同源） ----------
    print("\n[文本 ] 口语化查询定性检索（ef=64，top3）：")
    for q in TEXT_QUERIES:
        v = encode_ollama([q])[0]
        res = col.search(data=[v.tolist()], anns_field="embedding", param=sp, limit=3,
                         output_fields=["snippet", "category_path"])
        top = [(h.entity.get("category_path"), h.entity.get("snippet"), round(h.score, 3)) for h in res[0]]
        print(f"  \"{q}\" -> {top}")

    print("\n判读：recall@10 ≥0.98 索引健康；ANN P95 应比客户端暴力快 1~2 个数量级；"
          "过滤违规应=0；文本查询应命中对应品类。")
    connections.disconnect("default")


if __name__ == "__main__":
    main()
