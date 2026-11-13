#!/usr/bin/env python3
"""
检查 Oracle 与 MySQL 每张表的列类型是否匹配
输出：类型不匹配的列，以及建议的 ALTER TABLE 语句
"""

import oracledb
import pymysql
import re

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


def oracle_type_category(data_type, data_length, data_precision, data_scale):
    """将 Oracle 类型归一化，返回 (类别, MySQL建议类型)"""
    dt = data_type.upper()
    if dt in ("VARCHAR2", "VARCHAR", "NVARCHAR2"):
        if data_length and data_length > 500:
            return "TEXT", "text"
        return "VARCHAR", f"varchar({data_length or 255})"
    elif dt in ("CHAR", "NCHAR"):
        return "CHAR", f"char({data_length or 1})"
    elif dt == "NUMBER":
        if data_scale is None and data_precision is None:
            return "NUMBER", "varchar(40)"  # 通用数字，可能含精度
        if data_scale == 0 or data_scale is None:
            if data_precision and data_precision <= 4:
                return "TINYINT", "tinyint"
            elif data_precision and data_precision <= 6:
                return "SMALLINT", "smallint"
            elif data_precision and data_precision <= 10:
                return "INT", "int"
            else:
                return "BIGINT", "bigint"
        else:
            # 有小数
            p = data_precision or 20
            s = data_scale or 0
            return "DECIMAL", f"decimal({p},{s})"
    elif dt == "DATE":
        return "DATE", "datetime"
    elif dt in ("TIMESTAMP", "TIMESTAMP(6)", "TIMESTAMP WITH TIME ZONE"):
        return "TIMESTAMP", "datetime"
    elif dt in ("CLOB", "NCLOB"):
        return "CLOB", "text"
    elif dt == "BLOB":
        return "BLOB", "longblob"
    elif dt == "RAW":
        return "RAW", f"varbinary({data_length or 255})"
    else:
        return "OTHER", "text"


def mysql_type_category(col_type):
    """将 MySQL 类型归一化"""
    ct = col_type.lower()
    if "tinyint" in ct:
        return "TINYINT"
    elif "smallint" in ct:
        return "SMALLINT"
    elif "bigint" in ct:
        return "BIGINT"
    elif ct.startswith("int"):
        return "INT"
    elif "decimal" in ct or "numeric" in ct:
        return "DECIMAL"
    elif "float" in ct or "double" in ct:
        return "FLOAT"
    elif ct.startswith("varchar"):
        return "VARCHAR"
    elif ct.startswith("char"):
        return "CHAR"
    elif ct == "text" or ct.startswith("longtext") or ct.startswith("mediumtext"):
        return "TEXT"
    elif "datetime" in ct:
        return "DATETIME"
    elif "date" in ct:
        return "DATE"
    elif "timestamp" in ct:
        return "TIMESTAMP"
    elif "blob" in ct or "binary" in ct:
        return "BLOB"
    else:
        return "OTHER"


def extract_varchar_len(col_type):
    m = re.search(r'varchar\((\d+)\)', col_type, re.IGNORECASE)
    return int(m.group(1)) if m else None


def main():
    oracledb.defaults.fetchlobs = False
    oracle_conn = oracledb.connect(**ORACLE_CONFIG)
    oracle_cur = oracle_conn.cursor()

    mysql_conn = pymysql.connect(**MYSQL_CONFIG)
    mysql_cur = mysql_conn.cursor()

    total_issues = 0
    alter_statements = []

    for mysql_table, (owner, oracle_table) in TABLE_MAPPING.items():
        # Oracle 列信息
        oracle_cur.execute(
            "SELECT COLUMN_NAME, DATA_TYPE, DATA_LENGTH, DATA_PRECISION, DATA_SCALE "
            "FROM ALL_TAB_COLUMNS WHERE OWNER = :owner AND TABLE_NAME = :tname "
            "ORDER BY COLUMN_ID",
            {"owner": owner, "tname": oracle_table}
        )
        oracle_cols = {}
        for row in oracle_cur.fetchall():
            col_name = row[0].upper()
            oracle_cols[col_name] = {
                "type": row[1],
                "length": row[2],
                "precision": row[3],
                "scale": row[4],
            }

        # MySQL 列信息
        mysql_cur.execute(f"SHOW COLUMNS FROM `{mysql_table}`")
        mysql_cols = {}
        for row in mysql_cur.fetchall():
            col_name = row[0].upper()
            mysql_cols[col_name] = {
                "type": row[1],
                "null": row[2],
                "default": row[4],
                "extra": row[5],
            }

        # 逐列对比
        table_issues = []
        for col_name in sorted(mysql_cols.keys()):
            if col_name not in oracle_cols:
                continue

            oc = oracle_cols[col_name]
            mc = mysql_cols[col_name]

            o_cat, o_suggest = oracle_type_category(oc["type"], oc["length"], oc["precision"], oc["scale"])
            m_cat = mysql_type_category(mc["type"])

            # 检查类型类别不匹配
            is_mismatch = False
            reason = ""

            # VARCHAR 长度检查
            if o_cat == "VARCHAR" and m_cat == "VARCHAR":
                o_len = oc["length"] or 255
                m_len = extract_varchar_len(mc["type"])
                if m_len and o_len > m_len:
                    is_mismatch = True
                    reason = f"Oracle VARCHAR2({o_len}) > MySQL varchar({m_len})，数据会被截断"
                    o_suggest = f"varchar({o_len})"

            # CLOB → VARCHAR 不匹配
            elif o_cat == "CLOB" and m_cat == "VARCHAR":
                is_mismatch = True
                reason = f"Oracle CLOB → MySQL varchar，大文本会被截断"
                o_suggest = "text"

            # NUMBER → VARCHAR 不匹配
            elif o_cat in ("TINYINT", "SMALLINT", "INT", "BIGINT", "DECIMAL") and m_cat == "VARCHAR":
                is_mismatch = True
                reason = f"Oracle NUMBER({oc['precision']},{oc['scale']}) → MySQL varchar，应改为数字类型"

            # DATE/TIMESTAMP → VARCHAR 不匹配
            elif o_cat in ("DATE", "TIMESTAMP") and m_cat in ("VARCHAR", "TEXT"):
                is_mismatch = True
                reason = f"Oracle {oc['type']} → MySQL varchar，应改为 datetime"
                o_suggest = "datetime"

            # TIMESTAMP → DATE 精度丢失（可接受，但提示）
            elif o_cat == "TIMESTAMP" and m_cat == "DATETIME":
                pass  # datetime 精度足够

            if is_mismatch:
                table_issues.append((col_name, mc["type"], o_suggest, reason))

        if table_issues:
            print(f"\n{mysql_table} ({len(table_issues)}个问题):")
            for col_name, m_type, suggest, reason in table_issues:
                print(f"  - {col_name}: {m_type} → 建议 {suggest}")
                print(f"    原因: {reason}")
                total_issues += 1
                # 生成 ALTER 语句
                alter = f"ALTER TABLE `{mysql_table}` MODIFY `{col_name.lower()}` {suggest};"
                if alter not in alter_statements:
                    alter_statements.append(alter)

    print("\n" + "=" * 60)
    print(f"共发现 {total_issues} 个类型不匹配问题")

    if alter_statements:
        print("\n-- 修复 SQL 语句：")
        for sql in alter_statements:
            print(sql)

    oracle_cur.close()
    oracle_conn.close()
    mysql_cur.close()
    mysql_conn.close()


if __name__ == "__main__":
    main()
