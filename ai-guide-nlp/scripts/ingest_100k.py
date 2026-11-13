#!/usr/bin/env python3
"""真实向量灌入（10w 档，合作零售商式多品类语料）：唯一商品文案 → bge-m3 真实编码 → v2 schema 写入并保留

语料设计（相对旧版的改进：不再单一美妆模板翻词，而是按合作零售商货架建 10 个部门，
每部门独立品牌池/功效词/规格/人群/系列，句式 6 种轮换，行间结构异构）：
  面部护肤 22% / 身体护理 12% / 头发护理 12% / 口腔个卫 12% / 彩妆 10%
  健康保健 10% / 母婴 8% / 男性护理 5% / 香氛 4% / 家居日化 5%

流程：清理历史基准集合（保留业务集合 guide_sku_activity）→ 重建 guide_real_100k（v2 schema）
     → 流式灌入 → HNSW 构建 → 跨品类语义/标量冒烟。

用法：caffeinate -is .venv/bin/python scripts/ingest_100k.py [--num 100000]
预计：嵌入 15~30 分钟 + 索引 10~15 分钟（Ollama 开 OLLAMA_NUM_PARALLEL=4 提速）。
"""
import argparse
import bisect
import os
import sys
import time
import warnings
from concurrent.futures import ThreadPoolExecutor

try:
    from pymilvus.exceptions import PyMilvusDeprecationWarning
    warnings.filterwarnings("ignore", category=PyMilvusDeprecationWarning)
except ImportError:
    warnings.filterwarnings("ignore", message=".*ORM-style PyMilvus API.*")

from pymilvus import (
    Collection, CollectionSchema, DataType, FieldSchema, connections, utility,
)

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from init_milvus import encode_ollama  # noqa: E402
from app.config import MILVUS_URI  # noqa: E402

# ---------------- 合作零售商式品类体系（部门 → 品牌/功效/规格/人群/系列 池） ----------------
DEPTS = [
    {"dept": "面部护肤", "share": 0.22,
     "cats": ["面霜", "乳液", "精华", "爽肤水", "面膜", "洁面", "眼霜", "防晒乳", "唇部护理", "面部精油"],
     "brands": ["素研", "沁芳", "澜汐", "雪漾", "芸朵", "蓝溪", "木白", "云杉", "星野", "初植", "沐荷", "岚黛", "蓉悦", "花澈"],
     "attrs": ["保湿补水", "美白亮肤", "控油净颜", "舒缓修护", "紧致抗皱", "温和滋润", "清爽不油腻", "敏感肌可用", "熬夜急救", "提亮肤色", "深层清洁", "锁水保湿"],
     "specs": ["50g", "30ml", "100g", "200ml", "120ml", "15g", "75ml", "150ml", "5片装", "25ml"],
     "people": ["", "敏感肌", "干皮", "油皮", "混合肌", "孕妈可用"]},
    {"dept": "身体护理", "share": 0.12,
     "cats": ["沐浴露", "身体乳", "护手霜", "身体磨砂膏", "止汗香体露", "颈部精华", "身体防晒喷雾", "足部护理"],
     "brands": ["皎兰", "沁白", "蓉光", "晞朗", "芮欧", "澄棠", "汀兰", "珂蓝", "雪芙", "蓓蕊", "樾庭", "芳洲"],
     "attrs": ["持久留香", "温和洁净", "烟酰胺美白", "深层滋润", "清爽不黏腻", "去角质", "紧致弹润", "舒缓干燥", "清雅花香", "草本温和"],
     "specs": ["400ml", "250ml", "200ml", "100ml", "50ml", "300g", "150ml", "45g"],
     "people": ["", "干性肌肤", "敏感肌", "全家适用", "男士"]},
    {"dept": "头发护理", "share": 0.12,
     "cats": ["洗发水", "护发素", "发膜", "护发精油", "头皮精华", "染发剂", "定型喷雾"],
     "brands": ["荷风", "屿澈", "栖悦", "简植", "屿光", "凝萃", "拾蕊", "沅芷", "漾新", "皓汀", "萸芳", "梵澄"],
     "attrs": ["去屑止痒", "柔顺亮泽", "深层修护", "控油蓬松", "防脱固发", "染后护色", "滋润干燥", "无硅油", "草本养护", "氨基酸温和"],
     "specs": ["400ml", "200ml", "500ml", "100ml", "60ml", "150ml", "75g"],
     "people": ["", "油性头皮", "干性发质", "染烫受损", "细软扁塌"]},
    {"dept": "口腔个卫", "share": 0.12,
     "cats": ["牙膏", "牙刷", "漱口水", "牙线", "湿厕纸", "棉柔巾", "卫生巾", "纸巾"],
     "brands": ["栖迟", "昭雪", "芷宁", "蘅芜", "汀悦", "澈方", "屹禾", "湜芳", "莘月", "晏清", "禾晏", "澄瑜"],
     "attrs": ["美白去渍", "抗敏感", "清新口气", "护龈止血", "防蛀固齿", "温和无酒精", "超细软毛", "日夜组合", "日夜呵护", "绵柔亲肤"],
     "specs": ["120g", "100g", "2支装", "500ml", "250ml", "50抽", "3包装", "240mm×8片"],
     "people": ["", "儿童", "孕妇", "敏感牙龈", "全家适用"]},
    {"dept": "彩妆", "share": 0.10,
     "cats": ["口红", "粉底液", "睫毛膏", "眉笔", "眼影盘", "腮红", "卸妆水", "妆前乳", "定妆粉"],
     "brands": ["菀清", "甯芙", "湑禾", "莞宁", "澧兰", "莘野", "晏芷", "菡萏", "湑芳", "澹雅"],
     "attrs": ["持久不脱色", "雾面哑光", "水润显色", "显白提气色", "防水防汗", "轻薄服帖", "裸色日常", "浓密卷翘", "控油持妆", "温和卸妆"],
     "specs": ["3.5g", "30ml", "10ml", "0.8g", "9色盘", "4g", "150ml", "25ml"],
     "people": ["", "油皮", "干皮", "新手", "敏感肌"]},
    {"dept": "健康保健", "share": 0.10,
     "cats": ["维生素片", "益生菌", "鱼油软胶囊", "褪黑素", "蛋白粉", "膳食纤维", "钙片", "叶黄素"],
     "brands": ["甯馨", "素研", "沁芳", "澜汐", "雪漾", "芸朵", "蓝溪", "木白", "云杉", "星野", "初植", "沐荷"],
     "attrs": ["增强免疫", "改善睡眠", "护眼抗疲劳", "肠道健康", "补钙强骨", "运动营养", "日常补充", "女性专用", "男性活力", "中老年配方"],
     "specs": ["60粒", "90粒", "30袋", "450g", "120粒", "2g×30包", "150g", "180片"],
     "people": ["", "成人", "女性", "男性", "中老年"]},
    {"dept": "母婴", "share": 0.08,
     "cats": ["纸尿裤", "婴儿洗护", "婴儿面霜", "儿童防晒", "奶瓶", "辅食米粉", "儿童牙膏", "婴幼湿巾"],
     "brands": ["岚黛", "蓉悦", "花澈", "皎兰", "沁白", "晞朗", "芮欧", "澄棠", "汀兰", "珂蓝"],
     "attrs": ["超薄透气", "温和无刺激", "整夜干爽", "红屁屁护理", "物理防晒", "防胀气", "高铁高钙", "食品级", "无泪配方", "持久锁水"],
     "specs": ["NB码×56片", "L码×48片", "200ml", "100g", "240ml", "225g", "40g", "80抽"],
     "people": ["新生儿", "婴儿", "幼儿", "儿童", "敏感肌宝宝"]},
    {"dept": "男性护理", "share": 0.05,
     "cats": ["男士洗面奶", "须后水", "剃须泡", "男士控油乳", "男士洗发水", "男士香皂"],
     "brands": ["雪芙", "蓓蕊", "樾庭", "芳洲", "荷风", "屿澈", "栖悦", "简植"],
     "attrs": ["控油清爽", "舒缓剃须刺激", "密集泡沫", "提神醒肤", "去油光", "补水不油腻", "劲凉", "祛痘"],
     "specs": ["100g", "150ml", "200ml", "50ml", "400ml", "125g"],
     "people": ["", "油性肌肤", "敏感肌", "运动场景"]},
    {"dept": "香氛", "share": 0.04,
     "cats": ["香水", "香薰蜡烛", "无火香薰", "车载香氛", "身体香雾"],
     "brands": ["屿光", "凝萃", "拾蕊", "沅芷", "漾新", "皓汀", "萸芳", "梵澄"],
     "attrs": ["木质调", "花果香", "清新柑橘", "持久淡香", "浓香型", "淡雅日常", "约会必备", "礼盒装"],
     "specs": ["30ml", "50ml", "100ml", "200g", "80g", "120ml"],
     "people": ["", "女士", "男士", "中性"]},
    {"dept": "家居日化", "share": 0.05,
     "cats": ["洗衣液", "柔顺剂", "消毒液", "洗洁精", "驱蚊液", "空气清新剂", "洁厕剂"],
     "brands": ["栖迟", "昭雪", "芷宁", "蘅芜", "汀悦", "澈方", "屹禾", "湜芳", "莘月", "晏清"],
     "attrs": ["除菌除螨", "持久留香", "温和不伤手", "强效去渍", "婴儿衣物适用", "无磷环保", "柠檬清香", "薰衣草香"],
     "specs": ["2kg", "3kg", "1.5kg", "500ml", "1L×4", "650ml", "2L"],
     "people": ["", "婴儿家庭", "宠物家庭", "敏感人群"]},
]
SERIES = ["经典款", "焕活款", "轻润款", "臻选款", "水感款", "清透款"]
EXTRAS = ["", "门店同款", "热卖爆款", "新品上市", "会员专享", "限时特惠", "", ""]
TEMPLATES = [
    "{attr}{cat} {spec} {brand} {series}{ppl}{extra}",
    "{brand} {series} {cat} {spec} {attr}{ppl}{extra}",
    "{cat}（{series}）{spec} {brand} {attr}{ppl}",
    "{attr}型{cat}｜{brand} {spec} {series}{ppl}{extra}",
    "{brand} {cat} {attr} {series} {spec}{ppl}",
    "合作零售商在售 {cat} {brand} {spec} {attr} {series}{ppl}{extra}",
]


# 部门名额分配缓存（按 num 预计算整数边界，避免 frac 分配导致相邻行重复）
_ALLOC_CACHE = {}


def _alloc(num):
    if num not in _ALLOC_CACHE:
        starts, s = [], 0
        for d in DEPTS:
            cnt = int(round(d["share"] * num))
            starts.append((s, s + cnt))
            s += cnt
        _ALLOC_CACHE[num] = starts
    return _ALLOC_CACHE[num]


def _ppl(people):
    if not people:
        return ""
    return f" {people}" if people.endswith("适用") else f" {people}适用"


def build_row(idx, num=100000):
    """全局序号 → 部门（整数边界分配，严格按份额）→ 部门内混合进制分解（确定性、全局唯一）"""
    starts = _alloc(num)
    bounds_start = [a for a, _ in starts]
    di = bisect.bisect_right(bounds_start, idx) - 1
    di = max(0, min(di, len(starts) - 1))
    a0, _ = starts[di]
    d = DEPTS[di]
    inner = idx - a0
    radices = [len(d["brands"]), len(d["attrs"]), len(d["specs"]),
               len(d["people"]), len(SERIES), len(d["cats"])]
    n, picked = inner, []
    for r in radices:
        picked.append(n % r)
        n //= r
    b, a, sp, p, s, c = picked
    cat, brand = d["cats"][c], d["brands"][b].strip()
    attr, spec = d["attrs"][a], d["specs"][sp]
    people, series = d["people"][p], SERIES[s]
    extra = EXTRAS[(idx // 7) % len(EXTRAS)]
    tpl = TEMPLATES[(idx // 3) % len(TEMPLATES)]
    text = tpl.format(cat=cat, brand=brand, attr=attr, spec=spec,
                      ppl=_ppl(people), series=series,
                      extra=(f" {extra}" if extra else ""))
    store = "*" if idx % 10 != 0 else f"S{1 + idx % 5:03d}"
    status = "ON_SALE" if idx % 100 != 7 else "OFF_SALE"
    return {"id": f"SKU{idx:07d}", "store_scope": store, "status": status,
            "brand_id": brand, "category_path": f"合作零售商/{d['dept']}/{cat}", "snippet": text}


SMOKE_QUERIES = ["敏感肌可以用什么洗面奶", "去屑洗发水推荐一款", "儿童防蛀牙膏有吗",
                 "卸妆水哪个牌子好", "男士剃须后舒缓", "送礼的淡香水", "洗衣服除螨的洗衣液",
                 "熬夜后急救精华", "宝宝红屁屁用什么"]

CLEAN_PREFIXES = ("bench_", "guide_bench_")
CLEAN_EXACT = {"guide_real_100k"}
KEEP = {"guide_sku_activity"}


def clean_history():
    dropped = []
    for name in utility.list_collections():
        if name in KEEP:
            continue
        if name in CLEAN_EXACT or name.startswith(CLEAN_PREFIXES) or name.startswith("guide_real_"):
            Collection(name).drop()
            dropped.append(name)
    print(f"历史清理: 删除 {len(dropped)} 个集合 {dropped}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--num", type=int, default=100000)
    ap.add_argument("--collection", default="guide_real_100k")
    ap.add_argument("--chunk", type=int, default=2000)
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--batch", type=int, default=32)
    args = ap.parse_args()
    name = args.collection

    connections.connect(uri=MILVUS_URI)
    print(f"Milvus server: {utility.get_server_version()}")
    clean_history()

    dim = len(encode_ollama(["维度探测"])[0])
    fields = [
        FieldSchema("id", DataType.VARCHAR, is_primary=True, max_length=64),
        FieldSchema("source_type", DataType.VARCHAR, max_length=16),
        FieldSchema("store_scope", DataType.VARCHAR, max_length=256),
        FieldSchema("status", DataType.VARCHAR, max_length=16),
        FieldSchema("brand_id", DataType.VARCHAR, max_length=64),
        FieldSchema("category_path", DataType.VARCHAR, max_length=128),
        FieldSchema("snippet", DataType.VARCHAR, max_length=1024),
        FieldSchema("embedding", DataType.FLOAT_VECTOR, dim=dim),
    ]
    col = Collection(name, CollectionSchema(fields, description="retail-style 100k real ingest (v2)"))
    col.create_partition("SKU")
    print(f"collection {name} created (dim={dim}), num={args.num}, workers={args.workers}")

    t0 = time.time()
    pool = ThreadPoolExecutor(max_workers=args.workers)

    def embed_texts(texts):
        import numpy as np
        sub = max(1, len(texts) // args.workers + 1)
        parts = [texts[i:i + sub] for i in range(0, len(texts), sub)]

        def one(part):
            out, i, batch = [], 0, args.batch
            while i < len(part):
                b = min(batch, len(part) - i)
                try:
                    out.append(encode_ollama(part[i:i + b]))
                    i += b
                except RuntimeError:
                    if b > 1:
                        batch = max(1, b // 2)
                    else:
                        raise
            return np.vstack(out)

        return np.vstack(list(pool.map(one, parts)))

    inserted = 0
    for start in range(0, args.num, args.chunk):
        end = min(start + args.chunk, args.num)
        rows = [build_row(i, args.num) for i in range(start, end)]
        vecs = embed_texts([r["snippet"] for r in rows])
        col.insert(
            [[r["id"] for r in rows], ["SKU"] * (end - start),
             [r["store_scope"] for r in rows], [r["status"] for r in rows],
             [r["brand_id"] for r in rows], [r["category_path"] for r in rows],
             [r["snippet"] for r in rows], [v.tolist() for v in vecs]],
            partition_name="SKU",
        )
        inserted = end
        if start // args.chunk % 5 == 0:
            rate = inserted / (time.time() - t0)
            eta = (args.num - inserted) / rate / 60 if rate > 0 else -1
            print(f"  进度 {inserted}/{args.num}（{rate:.0f} rows/s，预计剩余 {eta:.0f} 分钟）")

    col.flush()
    print(f"[insert] 完成 {col.num_entities} 行，耗时 {(time.time() - t0) / 60:.0f} 分钟")

    t1 = time.time()
    col.create_index("embedding", {"metric_type": "IP", "index_type": "HNSW",
                                   "params": {"M": 16, "efConstruction": 200}})
    print(f"[index ] HNSW 构建耗时 {(time.time() - t1) / 60:.0f} 分钟")
    col.load()

    print("[smoke ] 跨品类语义检索自测（ef=64，与 Java 侧同参数）：")
    for q in SMOKE_QUERIES:
        v = encode_ollama([q])[0]
        hits = col.search(data=[v.tolist()], anns_field="embedding",
                          param={"metric_type": "IP", "params": {"ef": 64}},
                          limit=3, output_fields=["snippet", "category_path"])
        top = [(h.entity.get("category_path"), h.entity.get("snippet"), round(h.score, 3)) for h in hits[0]]
        print(f"  \"{q}\" -> {top}")

    expr = 'store_scope in ["*", "S001"] and status not in ["OFF_SALE", "ENDED"]'
    v = encode_ollama(["推荐一款洗发水"])[0]
    hits = col.search(data=[v.tolist()], anns_field="embedding",
                      param={"metric_type": "IP", "params": {"ef": 64}},
                      limit=20, expr=expr, output_fields=["store_scope", "status"])
    bad = [h.id for h in hits[0]
           if h.entity.get("store_scope") not in ("*", "S001")
           or h.entity.get("status") == "OFF_SALE"]
    print(f"[smoke ] 标量过滤（{expr}）: top20 违规 {len(bad)} 条（应为 0）")

    print(f"\n完成：集合 {name} 已保留（{col.num_entities} 条，10 部门多品类真实 bge-m3 向量）。")
    pool.shutdown()
    connections.disconnect("default")


if __name__ == "__main__":
    main()
