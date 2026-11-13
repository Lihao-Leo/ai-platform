#!/usr/bin/env python3
"""修复知识库SQL重复问题"""
import pymysql

conn = pymysql.connect(host='127.0.0.1', port=3306, user='ai_uat_db', password='CHANGE_ME_MYSQL_UAT', database='ai_uat_db', charset='utf8mb4')
cur = conn.cursor()

fixes = [
    # ID 22: LEFT JOIN tag → 子查询
    (22, '''SELECT CONCAT(DATE_FORMAT(p.START_TIME, '%Y'), '-', CASE WHEN p.SUSPENDED = '1' THEN '已暂停' WHEN NOW() < p.START_TIME THEN '未开始' WHEN NOW() > p.END_TIME THEN '已结束' ELSE '进行中' END) AS GROUP_KEY,
p.PROMOTION_NAME, p.START_TIME, p.END_TIME,
CASE WHEN p.SUSPENDED = '1' THEN '已暂停' WHEN NOW() < p.START_TIME THEN '未开始' WHEN NOW() > p.END_TIME THEN '已结束' ELSE '进行中' END AS STATUS_DESC,
p.ITEM_IDS, p.STORE_CODES,
(SELECT GROUP_CONCAT(tag.CUSTOM_NAME SEPARATOR '，') FROM ods_dm_promotion_tag tag WHERE tag.PROMOTION_ID = p.PROMOTION_ID AND tag.DELETE_MARK != '1') AS TAG_NAME
FROM ods_dm_promotion p
WHERE p.DELETE_MARK != '1' ''',
     'PROMOTION_NAME', None,
     '促销「{PROMOTION_NAME}」，{START_TIME} 至 {END_TIME}，{STATUS_DESC}，标签 {TAG_NAME}，商品 {ITEM_IDS}', None),

    # ID 23: LEFT JOIN → 子查询
    (23, '''SELECT t.THEME_NAME, t.DESCRIPTION, r.REPORT_TITLE, r.PRAISE_COUNT,
(SELECT GROUP_CONCAT(DISTINCT act.ITEM_NAME SEPARATOR '，') FROM ods_dm_trial_activity_sku act WHERE act.THEME_ID = r.THEME_ID AND act.DELETE_MARK != '1') AS ITEMS_TEXT
FROM ods_dm_trial_report r
LEFT JOIN ods_dm_trial_theme t ON r.THEME_ID = t.ID
WHERE r.REPORT_TITLE IS NOT NULL AND r.DELETE_MARK != '1' ''',
     'REPORT_TITLE', None, None, None),

    # ID 24: GROUP BY → 去掉，用子查询
    (24, '''SELECT CONCAT('G', MOD(CAST(SUBSTRING(CAST(CRC32(p.ID) AS CHAR), 1, 10) AS UNSIGNED), 2000)) AS GROUP_KEY,
p.TITLE, LEFT(p.CONTENT, 500) AS CONTENT_PART, p.PRAISE_COUNT,
(SELECT GROUP_CONCAT(DISTINCT CONCAT(ref.BRAND_NAME, ' ', ref.SPU_ID) SEPARATOR '，') FROM ods_dm_theme_posts_item_ref ref WHERE ref.POSTS_ID = p.ID AND ref.DELETE_MARK != '1') AS ITEMS_TEXT
FROM ods_dm_theme_posts p
WHERE p.DELETE_MARK != '1' AND p.SHELF_STATUS = '1' ''',
     'TITLE', None, None, None),

    # ID 25: LEFT JOIN → 子查询
    (25, '''SELECT pgc.TITLE, pgc.CLASSIFY AS CLASSIFY_DESC, pgc.PRAISE_COUNT,
(SELECT GROUP_CONCAT(DISTINCT CONCAT(pi.BRAND_NAME, ' ', pi.SPU_ID) SEPARATOR '，') FROM ods_dm_pgc_item pi WHERE pi.PGC_ID = pgc.ID AND pi.DELETE_MARK != '1') AS ITEMS_TEXT
FROM ods_dm_pgc pgc
WHERE pgc.DELETE_MARK != '1' AND pgc.SHELF_STATUS = '1' ''',
     'TITLE', None, None, None),

    # ID 27: JOIN rankings → 子查询
    (27, '''SELECT rl.RANKING_TITLE AS LIST_NAME, rl.CALC_FUNC AS CALC_FUNC_DESC, rl.DATE_TYPE AS DATE_TYPE_DESC,
CONCAT_WS(' > ', NULLIF(rl.LEVEL1_CATEGORY_NAME, ''), NULLIF(rl.LEVEL2_CATEGORY_NAME, ''), NULLIF(rl.LEVEL3_CATEGORY_NAME, '')) AS CATEGORY_INFO,
(SELECT GROUP_CONCAT(CONCAT(sr.RANKING, '. ', sr.SPU_NAME, '（热度 ', sr.HEAT, '）') SEPARATOR '；') FROM ods_dm_intelligent_spu_rankings sr WHERE sr.LIST_ID = rl.ID ORDER BY sr.RANKING) AS RANKING_LIST
FROM ods_dm_intelligent_ranking_lists rl
WHERE rl.DELETE_MARK != '1' ''',
     'LIST_NAME', None, None, None),

    # ID 42: source_id → CATEGORY_ID
    (42, '''SELECT c.CATEGORY_ID, c.NAME AS CATEGORY_NAME, c.LEVEL_C, p.NAME AS PARENT_NAME, c.TOTAL_SKU, c.TOTAL_SPU
FROM ods_cb_cb_category c LEFT JOIN ods_cb_cb_category p ON c.PARENT_ID = p.CATEGORY_ID
WHERE c.STATUS != -1 AND c.NAME IS NOT NULL''',
     'CATEGORY_ID', 'CATEGORY_NAME', None, None),

    # ID 43: source_id 加 ID 前缀
    (43, '''SELECT CONCAT(g.ID, '-', g.ACTIVITY_NAME) AS ACTIVITY_KEY, g.ACTIVITY_NAME, g.START_TIME, g.END_TIME, g.BUY_NUM, g.GIFT_NUM, g.TIPS,
(SELECT GROUP_CONCAT(DISTINCT CONCAT(i.ITEM_NAME, '(', i.ITEM_CODE, ')') SEPARATOR '；') FROM ods_dm_buy_gift_item i WHERE i.ACTIVITY_ID = g.ID AND i.DELETE_MARK = '0') AS ITEMS
FROM ods_dm_buy_gift g
WHERE g.DELETE_MARK = '0' ORDER BY g.START_TIME DESC''',
     'ACTIVITY_KEY', None, None, None),

    # ID 46: source_id 加类型前缀
    (46, '''SELECT TYPE_DESC, CONCAT(TYPE_DESC, ':', WORD) AS UNIQUE_WORD, WORD FROM (
  SELECT '搜索热点' AS TYPE_DESC, HOT_NAME AS WORD FROM ods_dm_item_search_hot_trend WHERE DELETE_MARK != '1' AND IS_EFFECT = '1'
  UNION ALL
  SELECT '搜索热词', WORD FROM ods_dm_item_search_hot_word WHERE DELETE_MARK != '1' AND IS_EFFECT = '1'
  UNION ALL
  SELECT CONCAT('关键词(', TYPE, ')'), WORD FROM ods_dm_item_search_key_word WHERE DELETE_MARK != '1' AND IS_EFFECT = '1'
) t''',
     'UNIQUE_WORD', None,
     '搜索配置「{TYPE_DESC}」：{WORD}', None),

    # ID 47: source_id 加类型前缀
    (47, '''SELECT CONCAT('[', TYPE_DESC, '] ', QUESTION) AS UNIQUE_QUESTION, TYPE_DESC, QUESTION, ANSWER FROM (
  SELECT '问答' AS TYPE_DESC, TITLE AS QUESTION, CONTENT AS ANSWER FROM ods_omni_cos_questions WHERE TITLE IS NOT NULL
  UNION ALL
  SELECT 'FAQ', CONTENT, ANSWER FROM ods_omni_cos_faq_knowledge WHERE CONTENT IS NOT NULL AND ANSWER IS NOT NULL
  UNION ALL
  SELECT '常用语', CONTENT, '' FROM ods_omni_cos_common_phrases WHERE CONTENT IS NOT NULL
) t''',
     'UNIQUE_QUESTION', None,
     '[{TYPE_DESC}] 问：{QUESTION}\n答：{ANSWER}', None),
]

for cfg_id, sql, sid, stitle, gtemplate, ctemplate in fixes:
    sets = ['query_sql = %s']
    vals = [sql]
    if sid:
        sets.append('source_id_field = %s')
        vals.append(sid)
    if stitle:
        sets.append('source_title_field = %s')
        vals.append(stitle)
    if gtemplate:
        sets.append('group_template = %s')
        vals.append(gtemplate)
    if ctemplate:
        sets.append('content_template = %s')
        vals.append(ctemplate)
    vals.append(cfg_id)
    cur.execute(f'UPDATE ews_ai_knowledge_config SET {", ".join(sets)} WHERE id = %s', vals)
    print(f'  ID={cfg_id}: 已更新', flush=True)

conn.commit()
print('\n全部更新完成，开始验证...\n', flush=True)

# 快速验证：EXPLAIN + LIMIT 1
cur.execute('SELECT id, query_sql, source_id_field FROM ews_ai_knowledge_config ORDER BY id')
for cfg_id, sql, sid in cur.fetchall():
    try:
        # 只验证 SQL 语法和列名
        cur.execute(f'{sql} LIMIT 1')
        cols = [d[0].upper() for d in cur.description]
        if sid.upper() not in cols:
            print(f'  ID={cfg_id}: FAIL - source_id "{sid}" 不在列中 {cols}', flush=True)
        else:
            print(f'  ID={cfg_id}: OK - {len(cols)}列, source_id={sid}', flush=True)
    except Exception as e:
        print(f'  ID={cfg_id}: FAIL - {str(e)[:100]}', flush=True)

cur.close()
conn.close()
