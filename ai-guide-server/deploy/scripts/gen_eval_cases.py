#!/usr/bin/env python3
"""评测集生成器：按 12 类意图生成评测用例写入 MySQL

两类来源：
1. 确定性模板（每类 5-8 条，可预测、可回归）
2. Qwen3:8B 生成变体（每类 5 条，多样化口语表达）

另生成检索用例：从 ads_product_v 抽真实商品名构造
"XXX 有货吗 / XXX 多少钱"（expected_source_ids=商品ID，验证召回+核验）

用法：python3 gen_eval_cases.py [--llm] [--db 127.0.0.1]
依赖：pip install pymysql requests（或用 --no-db 输出 SQL 文件）
"""
import argparse
import json
import sys
import time
import urllib.request

OLLAMA_URL = "http://127.0.0.1:11434"
OLLAMA_MODEL = "qwen2.5:1.5b-instruct-q4_K_M"

# 12 类意图：类目 → (expected_intent, 确定性模板列表)
INTENT_TEMPLATES = {
    "GREETING": ["你好", "您好呀", "在吗", "hi", "早上好"],
    "CHAT_CHITCHAT": ["你是谁", "谢谢啦", "你叫什么名字"],
    "STORE_CONSULT": ["你们几点开门", "门店地址在哪", "有停车位吗"],
    "AFTER_SALES": ["怎么退货", "会员积分怎么用", "可以换货吗"],
    "COMPLAINT_TRANSFER": ["我要投诉", "转人工", "叫店长来"],
    "PRODUCT_RECOMMEND": ["推荐一款面霜", "有什么好用的精华", "求推荐防晒", "买哪个洗面奶好"],
    "PRODUCT_CONSULT": ["这款面霜怎么样", "这两款有什么区别", "这个牌子口碑如何"],
    "USAGE_CONSULT": ["面霜怎么用", "敏感肌可以用吗", "多久见效"],
    "PRICE_CONSULT": ["这个多少钱", "面霜什么价格", "有优惠吗多少钱"],
    "STOCK_CONSULT": ["这个还有货吗", "有现货吗", "什么时候到货"],
    "ACTIVITY_CONSULT": ["现在有什么活动", "有满减吗", "优惠券怎么领"],
    "AVAILABILITY_CONSULT": ["这个下架了吗", "本店有卖吗", "还能买到吗"],
}

LLM_VARIANTS_PROMPT = (
    "你是电商导购评测集构建助手。为意图「{intent_name}」(编码 {intent_code}) 生成 {n} 条"
    "用户可能问的多样化口语问法（模拟真实顾客，长短不一、带口语词）。\n"
    "参考示例：{examples}\n"
    "只输出 JSON 数组，格式 [\"问法1\", \"问法2\", ...]，不要解释。"
)


def ollama_chat(prompt, timeout=90):
    req = urllib.request.Request(
        OLLAMA_URL + "/api/chat",
        data=json.dumps({
            "model": OLLAMA_MODEL,
            "messages": [{"role": "user", "content": prompt}],
            "temperature": 0.9,
            "options": {"num_predict": 400, "temperature": 0.9},
        }).encode(),
        headers={"Content-Type": "application/json"},
    )
    data = json.loads(urllib.request.urlopen(req, timeout=timeout).read())
    return data["message"]["content"]


def gen_llm_variants(intent_code, intent_name, n=5):
    examples = "、".join(INTENT_TEMPLATES[intent_code][:3])
    try:
        raw = ollama_chat(LLM_VARIANTS_PROMPT.format(
            intent_name=intent_name, intent_code=intent_code, n=n, examples=examples))
        # qwen3 thinking 模型可能带 <think> 块/前后缀文本：截取首个完整 JSON 数组
        i, j = raw.find("["), raw.rfind("]")
        if i < 0 or j <= i:
            print(f"  {intent_code}: LLM 输出无数组，跳过: {raw[:80]!r}")
            return []
        arr = json.loads(raw[i: j + 1])
        return [str(x).strip() for x in arr if str(x).strip()][:n]
    except Exception as e:
        print(f"  LLM 变体生成失败({intent_code}): {e}")
        return []


def gen_retrieval_cases():
    """从商品表抽真实商品构造检索/核验用例"""
    import pymysql
    conn = pymysql.connect(host=ARGS.db, user="root", password=ARGS.password,
                           database=ARGS.db_name, charset="utf8mb4")
    cur = conn.cursor()
    cur.execute("""
        SELECT ITEM_IDNT, ITEM_DESC, GRP_DESC FROM ads_product_v
        WHERE ITEM_DESC IS NOT NULL AND ITEM_DESC != '' AND LENGTH(ITEM_DESC) BETWEEN 5 AND 40
          AND GRP_DESC IN ('Skincare','Personal Care','Hair Care','Makeup')
        ORDER BY RAND() LIMIT %s""", (ARGS.retrieval_n,))
    cases = []
    for pid, name, grp in cur.fetchall():
        short = name.split(" ")[0] if " " in name else name[:8]
        cases.append({"question": f"{short} 有货吗", "expected_intent": "STOCK_CONSULT",
                      "expected_source_ids": pid, "expected_keywords": "",
                      "category": "retrieval", "remark": f"商品检索: {name[:30]}"})
        cases.append({"question": f"{name} 多少钱", "expected_intent": "PRICE_CONSULT",
                      "expected_source_ids": pid, "expected_keywords": "",
                      "category": "retrieval", "remark": "商品价格检索"})
    conn.close()
    return cases


def main():
    global ARGS
    ap = argparse.ArgumentParser()
    ap.add_argument("--db", default="127.0.0.1")
    ap.add_argument("--password", default="CHANGE_ME_LOCAL_DB")
    ap.add_argument("--db-name", default="ews_ai")
    ap.add_argument("--llm", action="store_true", help="启用 Qwen 生成变体")
    ap.add_argument("--retrieval-n", type=int, default=20)
    ap.add_argument("--no-db", action="store_true", help="只输出 SQL 到 stdout")
    ARGS = ap.parse_args()

    cases = []  # {question, expected_intent, category, remark}
    for code, templates in INTENT_TEMPLATES.items():
        for i, tpl in enumerate(templates):
            cases.append({"question": tpl, "expected_intent": code,
                          "category": "intent", "remark": "模板"})
        if ARGS.llm:
            variants = gen_llm_variants(code, code, 5)
            for v in variants:
                cases.append({"question": v, "expected_intent": code,
                              "category": "intent", "remark": "LLM变体"})
            print(f"  {code}: {len(templates)} 模板 + {len(variants)} LLM变体")
    cases.extend(gen_retrieval_cases())
    print(f"总用例: {len(cases)}")

    snow = 5_100_000_000_000
    sqls = []
    for i, c in enumerate(cases):
        snow += 1
        q = c["question"].replace("'", "''")
        eid = c.get("expected_source_ids", "").replace("'", "")
        rem = c.get("remark", "").replace("'", "")
        sqls.append(
            "INSERT IGNORE INTO ews_ai_eval_case (id, case_no, question, expected_intent, "
            "expected_source_ids, expected_keywords, store_code, category, enabled, remark, create_by) VALUES "
            f"({snow}, 'E{i:05d}', '{q}', '{c['expected_intent']}', "
            f"'{eid}', '', 'S001', '{c['category']}', 1, "
            f"'{rem}', 'gen');")
    sql_text = "SET NAMES utf8mb4;\n" + "\n".join(sqls)

    if ARGS.no_db:
        print(sql_text)
    else:
        import pymysql
        conn = pymysql.connect(host=ARGS.db, user="root", password=ARGS.password,
                               database=ARGS.db_name, charset="utf8mb4")
        cur = conn.cursor()
        for s in sqls:
            try:
                cur.execute(s)
            except Exception as e:
                print("skip:", str(e)[:60])
        conn.commit()
        cur.execute("SELECT COUNT(*) FROM ews_ai_eval_case")
        print("eval_case 总数:", cur.fetchone()[0])


if __name__ == "__main__":
    main()
