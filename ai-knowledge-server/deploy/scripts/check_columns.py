#!/usr/bin/env python3
"""
检查 Oracle 与 MySQL 表的列是否一一对应
"""

import oracledb
import pymysql
import sys

ORACLE_CONFIG = {
    "user": "READONLY_DW",
    "password": "CHANGE_ME_DB_PRD",
    "dsn": "dw-source.example.internal:1521/ORCLPRD1",
}

MYSQL_CONFIG = {
    "host": "127.0.0.1",
    "port": 3306,
    "user": "ai_uat_db",
    "password": "CHANGE_ME_MYSQL_UAT",
    "database": "ai_uat_db",
    "charset": "utf8mb4",
}

TABLE_MAPPING = {
    "ads_product_v": ("ADS", "ADS_PRODUCT_V"),
    "dim_organization": ("DIM", "DIM_ORGANIZATION"),
    "itf_wdc2ai_dim_region": ("BO_REPORT", "ITF_WDC2AI_DIM_REGION"),
    "itf_wdc2rc_product": ("BO_REPORT", "ITF_WDC2RC_PRODUCT"),
    "ods_cb_cb_brand": ("ODS", "ODS_CB_CB_BRAND"),
    "ods_cb_cb_category": ("ODS", "ODS_CB_CB_CATEGORY"),
    "ods_cb_cb_effect": ("ODS", "ODS_CB_CB_EFFECT"),
    "ods_cb_cb_product_composition": ("ODS", "ODS_CB_CB_PRODUCT_COMPOSITION"),
    "ods_cb_cb_product_sku": ("ODS", "ODS_CB_CB_PRODUCT_SKU"),
    "ods_cb_cb_scene_tag": ("ODS", "ODS_CB_CB_SCENE_TAG"),
    "ods_cb_cb_sku_effect_tag_image_view": ("ODS", "ODS_CB_CB_SKU_EFFECT_TAG_IMAGE_VIEW"),
    "ods_cb_cb_spu_content": ("ODS", "ODS_CB_CB_SPU_CONTENT"),
    "ods_dm_buy_gift": ("ODS", "ODS_DM_BUY_GIFT"),
    "ods_dm_buy_gift_item": ("ODS", "ODS_DM_BUY_GIFT_ITEM"),
    "ods_dm_item_search_hot_trend": ("ODS", "ODS_DM_ITEM_SEARCH_HOT_TREND"),
    "ods_dm_item_search_hot_word": ("ODS", "ODS_DM_ITEM_SEARCH_HOT_WORD"),
    "ods_dm_item_search_key_word": ("ODS", "ODS_DM_ITEM_SEARCH_KEY_WORD"),
    "ods_dm_pgc": ("ODS", "ODS_DM_PGC"),
    "ods_dm_pgc_item": ("ODS", "ODS_DM_PGC_ITEM"),
    "ods_dm_pgc_theme_ref": ("ODS", "ODS_DM_PGC_THEME_REF"),
    "ods_dm_promotion": ("ODS", "ODS_DM_PROMOTION"),
    "ods_dm_promotion_tag": ("ODS", "ODS_DM_PROMOTION_TAG"),
    "ods_dm_sku": ("ODS", "ODS_DM_SKU"),
    "ods_dm_theme_posts": ("ODS", "ODS_DM_THEME_POSTS"),
    "ods_dm_theme_posts_item_ref": ("ODS", "ODS_DM_THEME_POSTS_ITEM_REF"),
    "ods_dm_theme_posts_ref": ("ODS", "ODS_DM_THEME_POSTS_REF"),
    "ods_dm_trial_activity_sku": ("ODS", "ODS_DM_TRIAL_ACTIVITY_SKU"),
    "ods_dm_trial_report": ("ODS", "ODS_DM_TRIAL_REPORT"),
    "ods_dm_trial_theme": ("ODS", "ODS_DM_TRIAL_THEME"),
    "ods_dm_intelligent_ranking_lists": ("ODS", "ODS_DM_INTELLIGENT_RANKING_LISTS"),
    "ods_dm_intelligent_spu_rankings": ("ODS", "ODS_DM_INTELLIGENT_SPU_RANKINGS"),
    "ods_omni_cos_common_phrases": ("ODS", "ODS_OMNI_COS_COMMON_PHRASES"),
    "ods_omni_cos_faq_knowledge": ("ODS", "ODS_OMNI_COS_FAQ_KNOWLEDGE"),
    "ods_omni_cos_questions": ("ODS", "ODS_OMNI_COS_QUESTIONS"),
    "ods_plm_plm_product_head": ("ODS", "ODS_PLM_PLM_PRODUCT_HEAD"),
}


def main():
    tables = TABLE_MAPPING
    if len(sys.argv) > 1:
        specified = set(sys.argv[1:])
        tables = {k: v for k, v in TABLE_MAPPING.items() if k in specified}

    oracledb.defaults.fetchlobs = False
    oracle_conn = oracledb.connect(**ORACLE_CONFIG)
    oracle_cur = oracle_conn.cursor()

    mysql_conn = pymysql.connect(**MYSQL_CONFIG)
    mysql_cur = mysql_conn.cursor()

    ok_count = 0
    fail_count = 0

    for mysql_table, (owner, oracle_table) in tables.items():
        # MySQL 列
        try:
            mysql_cur.execute(f"SHOW COLUMNS FROM `{mysql_table}`")
            mysql_cols = {row[0].upper() for row in mysql_cur.fetchall()}
        except Exception as e:
            print(f"  ERROR {mysql_table}: MySQL表不存在或查询失败 - {e}")
            fail_count += 1
            continue

        # Oracle 列
        try:
            oracle_cur.execute(
                "SELECT COLUMN_NAME FROM ALL_TAB_COLUMNS "
                "WHERE OWNER = :owner AND TABLE_NAME = :tname ORDER BY COLUMN_ID",
                {"owner": owner, "tname": oracle_table}
            )
            oracle_cols = {row[0].upper() for row in oracle_cur.fetchall()}
        except Exception as e:
            print(f"  ERROR {mysql_table}: Oracle查询失败 - {e}")
            fail_count += 1
            continue

        if not oracle_cols:
            print(f"  ERROR {mysql_table}: Oracle表 {owner}.{oracle_table} 无列或不存在")
            fail_count += 1
            continue

        # 对比
        only_mysql = sorted(mysql_cols - oracle_cols)
        only_oracle = sorted(oracle_cols - mysql_cols)
        common = sorted(mysql_cols & oracle_cols)

        if only_mysql or only_oracle:
            print(f"\n  MISMATCH {mysql_table} ({len(common)}列匹配)")
            if only_mysql:
                print(f"    仅MySQL有({len(only_mysql)}): {', '.join(only_mysql)}")
            if only_oracle:
                print(f"    仅Oracle有({len(only_oracle)}): {', '.join(only_oracle)}")
            fail_count += 1
        else:
            print(f"  OK   {mysql_table:45s} {len(common):>3}列完全匹配")
            ok_count += 1

    print("=" * 60)
    print(f"完成: 匹配 {ok_count}, 不匹配 {fail_count}")

    oracle_cur.close()
    oracle_conn.close()
    mysql_cur.close()
    mysql_conn.close()


if __name__ == "__main__":
    main()
