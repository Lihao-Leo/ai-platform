#!/usr/bin/env python3
"""Langfuse Dataset 种子推送器：把 dataset-seeds/*.jsonl 导入评测集

主链路（业务库为主数据）：--to-db 导入 ews_ai_eval_case → DatasetSync 投影到 Langfuse（T2 Java 组件）
联调通道（直推 Langfuse，仅本地开发用）：默认模式

用法：
  # 1. 校验 + 预览（不写任何存储）
  python3 seed_langfuse_datasets.py --dry-run

  # 2. 主链路：种子导入业务库 ews_ai_eval_case（幂等：按 question 去重）
  python3 seed_langfuse_datasets.py --to-db

  # 3. 联调：直推本地 Langfuse（已存在的 input 内容自动跳过）
  export LANGFUSE_URL=http://localhost:3000
  export LANGFUSE_PUBLIC_KEY=pk-... LANGFUSE_SECRET_KEY=sk-...
  python3 seed_langfuse_datasets.py

  # 4. 检索集换真实数据（从 ads_product_v 抽真实商品，替代静态种子）
  python3 seed_langfuse_datasets.py --to-db --from-db --db 127.0.0.1 --password CHANGE_ME_LOCAL_DB

依赖：仅标准库（--from-db / --to-db 需要 pymysql）
"""
import argparse
import glob
import json
import os
import sys
import urllib.error
import urllib.request

SEED_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "dataset-seeds")
DEFAULT_RETRIEVAL_N = 20


# ---------------------------------------------------------------- Langfuse client
def api(method, path, payload=None, timeout=30):
    url = ARGS.url.rstrip("/") + path
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(url, data=data, method=method, headers={
        "Content-Type": "application/json",
        "Authorization": "Basic " + __import__("base64").b64encode(
            f"{ARGS.public_key}:{ARGS.secret_key}".encode()).decode(),
    })
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        body = resp.read().decode()
    return json.loads(body) if body else {}


def ensure_dataset(name):
    try:
        api("POST", "/api/public/datasets", {"name": name})
    except urllib.error.HTTPError as e:
        if e.code not in (409, 400):   # 409=已存在；部分版本重复创建返回400
            raise
    ds = api("GET", f"/api/public/datasets/{urllib.parse.quote(name)}")
    return (ds.get("data") or ds).get("id")   # 兼容 v2 裸对象 / v3 {data:{}} 包装


def existing_inputs(dataset_name):
    """已存在条目的 input 集合（去重键：content + mentionedSkuIds）
    注：部分 Langfuse 版本 dataset-items 的 datasetId 查询参数不生效（返回全项目条目），
    故拉全量后按 datasetName 客户端过滤，避免跨 dataset 误判重复。"""
    seen, page = set(), 1
    while True:
        resp = api("GET", f"/api/public/dataset-items?page={page}&limit=100")
        rows = resp.get("data", [])
        for row in rows:
            if row.get("datasetName") != dataset_name:
                continue
            seen.add(dedup_key(row.get("input") or {}))
        if len(rows) < 100:
            return seen
        page += 1


def dedup_key(inp):
    return json.dumps(inp, sort_keys=True, ensure_ascii=False)


def push_dataset(name, items):
    ensure_dataset(name)
    seen = existing_inputs(name)
    created = skipped = 0
    for item in items:
        if dedup_key(item["input"]) in seen:
            skipped += 1
            continue
        api("POST", "/api/public/dataset-items", {
            "datasetName": name,
            "input": item["input"],
            "expectedOutput": item.get("expectedOutput", ""),
            "metadata": item.get("metadata", {}),
        })
        created += 1
    print(f"  {name}: 新增 {created} / 已存在跳过 {skipped} / 该 dataset 现有 {len(seen) + created} 条")
    return created


# ---------------------------------------------------------------- 真实商品表生成检索用例
def gen_retrieval_from_db():
    """对齐 gen_eval_cases.py：从 ads_product_v 抽真实商品构造问法（golden=ITEM_IDNT）"""
    import pymysql
    conn = pymysql.connect(host=ARGS.db, user="root", password=ARGS.password,
                           database=ARGS.db_name, charset="utf8mb4")
    cur = conn.cursor()
    cur.execute("""
        SELECT ITEM_IDNT, ITEM_DESC, GRP_DESC FROM ads_product_v
        WHERE ITEM_DESC IS NOT NULL AND ITEM_DESC != '' AND LENGTH(ITEM_DESC) BETWEEN 5 AND 40
          AND GRP_DESC IN ('Skincare','Personal Care','Hair Care','Makeup')
        ORDER BY RAND() LIMIT %s""", (ARGS.retrieval_n,))
    items = []
    for i, (pid, name, grp) in enumerate(cur.fetchall()):
        short = name.split(" ")[0] if " " in name else name[:8]
        base = {"category": "retrieval", "source": "ads_db", "difficulty": "easy", "grp": grp}
        items.append({"datasetName": "guide-retrieval-golden",
                      "input": {"content": f"{short} 有货吗", "storeCode": "S001"},
                      "expectedOutput": "",
                      "metadata": {**base, "sid": f"DB-{i:03d}a", "expectedIntent": "STOCK_CONSULT",
                                   "expectedSourceIds": str(pid), "remark": f"商品检索: {name[:30]}"}})
        items.append({"datasetName": "guide-retrieval-golden",
                      "input": {"content": f"{name} 多少钱", "storeCode": "S001"},
                      "expectedOutput": "",
                      "metadata": {**base, "sid": f"DB-{i:03d}b", "expectedIntent": "PRICE_CONSULT",
                                   "expectedSourceIds": str(pid), "remark": "商品价格检索"}})
    conn.close()
    return items


# ---------------------------------------------------------------- 业务库导入（主链路）
def push_to_db(name, items):
    """导入 ews_ai_eval_case（评测集主数据）。
    幂等键：question 精确匹配；case_no = metadata.sid（=Langfuse 同步幂等键）。"""
    import pymysql
    import time as _time
    conn = pymysql.connect(host=ARGS.db, user="root", password=ARGS.password,
                           database=ARGS.db_name, charset="utf8mb4")
    cur = conn.cursor()
    cur.execute("SELECT question, category FROM ews_ai_eval_case WHERE is_deleted = 0")
    seen_keys = {(r[0].strip(), r[1].strip()) for r in cur.fetchall()}

    created = skipped = 0
    for item in items:
        inp = item["input"]
        meta = item.get("metadata", {})
        question = (inp.get("content") or "").strip()
        category = (meta.get("category") or name.replace("guide-", ""))[:32]
        if not question:
            skipped += 1
            continue
        if (question, category) in seen_keys:
            skipped += 1
            continue
        case_no = meta.get("sid") or f"IMP-{int(_time.time())}-{skipped + created}"
        row_id = int(_time.time() * 1000) * 1000 + created   # 时间派生雪花风格ID，仅种子导入用
        cur.execute(
            "INSERT INTO ews_ai_eval_case (id, case_no, question, expected_intent, expected_source_ids,"
            " expected_keywords, expected_output, metadata, store_code, category, enabled, remark, create_by)"
            " VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)",
            (row_id, case_no[:32], question[:500],
             (meta.get("expectedIntent") or "")[:32],
             str(meta.get("expectedSourceIds") or "")[:512],
             ",".join(meta.get("expectedKeywords") or [])[:512],
             (item.get("expectedOutput") or "")[:1000],
             json.dumps(meta, ensure_ascii=False)[:2000],
             (inp.get("storeCode") or "S001")[:32],
             category,
             1,
             (f"[{meta.get('difficulty','')}] {meta.get('remark','')}".strip())[:255],
             "seed"))
        seen_keys.add((question, category))
        created += 1
    conn.commit()
    cur.execute("SELECT COUNT(*) FROM ews_ai_eval_case WHERE is_deleted = 0")
    total = cur.fetchone()[0]
    conn.close()
    print(f"  {name}: 新增 {created} / 已存在跳过 {skipped} / 表内现有 {total} 条")
    return created


# ---------------------------------------------------------------- main
def load_seeds():
    items = []
    for path in sorted(glob.glob(os.path.join(SEED_DIR, "*.jsonl"))):
        with open(path, encoding="utf-8") as f:
            for line_no, line in enumerate(f, 1):
                line = line.strip()
                if not line:
                    continue
                try:
                    items.append(json.loads(line))
                except json.JSONDecodeError as e:
                    sys.exit(f"[FATAL] {os.path.basename(path)}:{line_no} JSON 解析失败: {e}")
    return items


def main():
    global ARGS
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true", help="只校验并统计，不写入")
    ap.add_argument("--to-db", action="store_true", help="主链路：导入 ews_ai_eval_case 业务库")
    ap.add_argument("--from-db", action="store_true", help="检索集改用真实商品表生成（替代静态种子）")
    ap.add_argument("--url", default=os.environ.get("LANGFUSE_URL", "http://localhost:3000"))
    ap.add_argument("--public-key", default=os.environ.get("LANGFUSE_PUBLIC_KEY", ""))
    ap.add_argument("--secret-key", default=os.environ.get("LANGFUSE_SECRET_KEY", ""))
    ap.add_argument("--db", default="127.0.0.1")
    ap.add_argument("--password", default="CHANGE_ME_LOCAL_DB")
    ap.add_argument("--db-name", default="ews_ai")
    ap.add_argument("--retrieval-n", type=int, default=DEFAULT_RETRIEVAL_N)
    ARGS = ap.parse_args()

    items = load_seeds()
    if ARGS.from_db:
        items = [i for i in items if i["datasetName"] != "guide-retrieval-golden"]
        items += gen_retrieval_from_db()

    by_dataset = {}
    for item in items:
        by_dataset.setdefault(item["datasetName"], []).append(item)

    print("种子规模：")
    for name in sorted(by_dataset):
        rows = by_dataset[name]
        sids = [r["metadata"].get("sid", "?") for r in rows]
        dup = len(sids) - len(set(sids))
        hard = sum(1 for r in rows if r["metadata"].get("difficulty") == "hard")
        print(f"  {name}: {len(rows)} 条 (hard={hard}, sid重复={dup})")
    if dup:
        sys.exit("[FATAL] 存在重复 sid，先修复种子文件")

    if ARGS.dry_run:
        print("dry-run 结束，未写入任何存储")
        return

    if ARGS.to_db:
        print("导入业务库：")
        total = sum(push_to_db(name, rows) for name, rows in sorted(by_dataset.items()))
        print(f"完成，共新增 {total} 条")
        return

    if not (ARGS.public_key and ARGS.secret_key):
        sys.exit("[FATAL] 缺少 LANGFUSE_PUBLIC_KEY / LANGFUSE_SECRET_KEY")

    print("推送：")
    total = sum(push_dataset(name, rows) for name, rows in sorted(by_dataset.items()))
    print(f"完成，共新增 {total} 条")


if __name__ == "__main__":
    main()
