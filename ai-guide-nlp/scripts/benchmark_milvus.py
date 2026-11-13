#!/usr/bin/env python3
"""Milvus 容量基准脚本：本地 standalone 承载百万级向量前的实测校准

用法（在 ai-guide-nlp 下，MILVUS_URI 同 init_milvus.py；dim 与环境 embedding 模型一致，bge-m3=1024）：
  .venv/bin/python scripts/benchmark_milvus.py --num 100000 --dim 1024 --recall  # 10w 冒烟 + 召回率对拍
  .venv/bin/python scripts/benchmark_milvus.py --num 1000000 --dim 1024          # 100w 实测（VM 内存≥12GB、磁盘≥10GB）
  .venv/bin/python scripts/benchmark_milvus.py --num 1000000 --dim 1024 --index ivf_sq8  # 量化档对照（内存约-75%）

产出：插入吞吐、索引构建耗时、load 耗时、检索延迟 P50/P95/P99、（可选）召回率，
以及按 100w/300w/500w/1000w 的外推表（HNSW 与 IVF_SQ8 两档）。判据：
  - 100w × 1024 维 HNSW(M=16) 加载态 ≈ 7.5GB（向量 4.1GB + 图 ~130MB + Milvus 自身 ~3GB）；
    Docker Desktop 给 VM 的内存 >=12GB 即可承载
  - 检索 P95 < 50ms（ef=64、100w 量级、CPU）为达标；超标先查 ef 与内存限流
  - 千万级（1000w）原始向量 ~41GB，本地不可行：以 100w 实测线性外推 + 生产集群同脚本实测
"""
import argparse
import os
import time

import numpy as np
from pymilvus import (
    Collection, CollectionSchema, DataType, FieldSchema, connections, utility,
)


def rand_unit_vectors(n, dim, rng):
    """随机单位向量（归一化后 IP 即余弦，与线上 bge/text-embedding 归一化口径一致）"""
    v = rng.standard_normal((n, dim)).astype(np.float32)
    v /= np.linalg.norm(v, axis=1, keepdims=True)
    return v


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--uri", default=os.getenv("MILVUS_URI", "http://host.docker.internal:19530"))
    ap.add_argument("--collection", default="bench_capacity")
    ap.add_argument("--num", type=int, default=100000, help="向量条数（先 10w 档外推，再上 100w 实测）")
    ap.add_argument("--dim", type=int, default=512, help="向量维度（与线上 embedding 模型一致）")
    ap.add_argument("--batch", type=int, default=2000)
    ap.add_argument("--ef", type=int, default=64)
    ap.add_argument("--m", type=int, default=16, help="HNSW M")
    ap.add_argument("--efc", type=int, default=200, help="HNSW efConstruction")
    ap.add_argument("--recall", action="store_true", help="全量暴力对拍 recall@10（真值覆盖全库；100w 时客户端需约 8GB 内存）")
    ap.add_argument("--index", choices=["hnsw", "ivf_sq8"], default="hnsw",
                    help="索引类型：hnsw（默认，高质量）或 ivf_sq8（SQ8 量化，内存约降四分之三，大档位/对照用）")
    ap.add_argument("--nprobe", type=int, default=32, help="IVF_SQ8 的检索 nprobe")
    ap.add_argument("--keep", action="store_true", help="结束后保留集合（默认删除）")
    args = ap.parse_args()

    rng = np.random.default_rng(42)
    connections.connect(uri=args.uri)
    name = args.collection
    if utility.has_collection(name):
        Collection(name).drop()
        print(f"dropped existing {name}")

    fields = [
        FieldSchema("id", DataType.INT64, is_primary=True),
        FieldSchema("store_scope", DataType.VARCHAR, max_length=16),
        FieldSchema("embedding", DataType.FLOAT_VECTOR, dim=args.dim),
    ]
    col = Collection(name, CollectionSchema(fields))
    col.create_partition("p0")

    # 1) 插入吞吐
    t0 = time.time()
    for start in range(0, args.num, args.batch):
        end = min(start + args.batch, args.num)
        n = end - start
        vecs = rand_unit_vectors(n, args.dim, rng)
        col.insert(
            [list(range(start, end)), ["*"] * n, [v.tolist() for v in vecs]],
            partition_name="p0",
        )
        if (start // args.batch) % 10 == 0:
            col.flush()
    col.flush()
    dt_ins = time.time() - t0
    print(f"[insert] {args.num} rows in {dt_ins:.1f}s -> {args.num / dt_ins:,.0f} rows/s")

    # 2) 索引构建
    t0 = time.time()
    if args.index == "hnsw":
        index_params = {"metric_type": "IP", "index_type": "HNSW",
                        "params": {"M": args.m, "efConstruction": args.efc}}
    else:
        index_params = {"metric_type": "IP", "index_type": "IVF_SQ8", "params": {"nlist": 2048}}
    col.create_index("embedding", index_params)
    print(f"[index ] {index_params['index_type']} {index_params['params']} built in {time.time() - t0:.1f}s")

    # 3) load
    t0 = time.time()
    col.load()
    print(f"[load  ] {time.time() - t0:.1f}s, num_entities={col.num_entities}")

    # 4) 检索延迟
    if args.index == "hnsw":
        sp = {"metric_type": "IP", "params": {"ef": args.ef}}
        tag = f"hnsw ef={args.ef}"
    else:
        sp = {"metric_type": "IP", "params": {"nprobe": args.nprobe}}
        tag = f"ivf_sq8 nprobe={args.nprobe}"
    nq, times = 200, []
    qvecs = rand_unit_vectors(nq, args.dim, rng)
    for i in range(nq):
        t0 = time.time()
        col.search(data=[qvecs[i].tolist()], anns_field="embedding",
                   param=sp, limit=10, output_fields=["store_scope"])
        times.append((time.time() - t0) * 1000)
    times.sort()
    p = lambda q: times[min(int(len(times) * q), len(times) - 1)]
    print(f"[search] {tag} nq={nq}: P50={p(0.50):.1f}ms P95={p(0.95):.1f}ms P99={p(0.99):.1f}ms")
    ok = p(0.95) < 50
    print(f"[search] P95 {'<50ms 达标' if ok else '>=50ms 超标（查 ef/内存/限流）'}")

    # 5) 召回率对拍（可选）
    if args.recall:
        qs = rand_unit_vectors(20, args.dim, rng)
        # 全量真值对拍：真值必须与 ANN 检索同范围（全库）。
        print("[recall] 全量拉取向量计算真值（大库需数分钟与客户端内存）...")
        ids_list, chunks = [], []
        # ORM QueryIterator 非可迭代对象，用 next()/close() 逐批取（pymilvus 2.3+ 同款接口）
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
        print(f"[recall] 自检: rows={mat.shape[0]}, 向量范数 min/max={norms.min():.4f}/{norms.max():.4f}"
              f"（应≈1.0；偏离说明取回向量与灌数口径不一致）")
        sp_r = {"metric_type": "IP",
                "params": ({"ef": max(args.ef, 128)} if args.index == "hnsw" else {"nprobe": 128})}
        recalls = []
        for i in range(len(qs)):
            scores = mat @ qs[i]
            # 直接在原分数上取 top10（-scores 变体会取到最小分数，导致假 0——2026-09-26 修复）
            gt = np.argpartition(scores, -10)[-10:]
            gt_ids = set(ids_db[gt].tolist())
            hits = col.search(data=[qs[i].tolist()], anns_field="embedding",
                              param=sp_r, limit=10)
            if i == 0:
                # 恒等探针：用库内精确 top-1 向量反查，返回 pk 应等于其自身、距离≈1.0
                probe_pk = int(ids_db[gt[-1]])
                probe_vec = mat[gt[-1]]
                ph = col.search(data=[probe_vec.tolist()], anns_field="embedding",
                                param=sp_r, limit=1)[0][0]
                print(f"[recall][诊断] 恒等探针: 精确top1 pk={probe_pk} -> 检索top1 pk={int(ph.id)}, "
                      f"distance={ph.distance:.4f}（pk 应相同且 distance≈1.0；不符= id/向量错位）")
                print(f"[recall][诊断] gt_ids样例={sorted(gt_ids)[:5]}, ANN_ids样例={[int(h.id) for h in hits[0]][:5]}")
            recalls.append(len(gt_ids & {int(h.id) for h in hits[0]}) / 10)
        print(f"[recall] recall@10 = {np.mean(recalls):.3f}（对拍全库 {mat.shape[0]} 行；目标 >=0.95，低于则调大 ef/nprobe 或 M）")

    print("\n===== 外推表（加载态 = 向量 + 图/码本 + Milvus 自身 ~3GB；HNSW 图 ~130MB/百万）=====")
    for scale in (1_000_000, 3_000_000, 5_000_000, 10_000_000):
        hnsw = scale * args.dim * 4 * 1.08 / 1024 ** 3 + scale / 1_000_000 * 0.13 + 3
        sq8 = scale * args.dim * 1.1 * 1.08 / 1024 ** 3 + 3
        print(f"  {scale / 10000:>4.0f}w x dim{args.dim}: HNSW ~{hnsw:5.1f}GB | IVF_SQ8 ~{sq8:5.1f}GB"
              f" | 插入 ~{scale / (args.num / dt_ins) / 60:4.0f} 分钟")
    print("  生产档位（1024 维）：100w→16GB 单机；300w~500w→32~64GB standalone；1000w→分布式 3×32GB 或 2.4+ HNSW_SQ8 单机")
    print("  本地验证上限 100w~200w；千万级按本表线性外推 + 生产集群同脚本实测")

    if not args.keep:
        col.drop()
        print(f"\ncleaned up {name}（--keep 可保留）")
    connections.disconnect("default")


if __name__ == "__main__":
    main()
