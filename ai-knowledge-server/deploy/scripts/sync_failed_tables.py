#!/usr/bin/env python3
"""
修复2张失败表的专用脚本
- ods_dm_sku: ROWNUM分段，每段独立查询避免ORA-01555
- ods_dm_trial_report: 编码容错 + ROWNUM分段
"""

import oracledb
import pymysql
import re
import time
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

CHUNK_SIZE = 10000  # 每段10000行，独立查询


def get_mysql_columns(mysql_cur, mysql_table):
    """获取MySQL表结构"""
    mysql_cur.execute(f"SHOW COLUMNS FROM `{mysql_table}`")
    col_info = mysql_cur.fetchall()
    mysql_columns = [row[0] for row in col_info]
    col_types = [row[1].lower() for row in col_info]

    yn_cols = set()
    varchar_limits = {}
    for i, ct in enumerate(col_types):
        if "tinyint" in ct or "int" in ct:
            yn_cols.add(i)
        elif "varchar" in ct:
            m = re.search(r'varchar\((\d+)\)', ct)
            if m:
                varchar_limits[i] = int(m.group(1))

    return mysql_columns, yn_cols, varchar_limits


def convert_row_safe(row, yn_cols, varchar_limits):
    """安全转换行数据（编码容错）"""
    converted = []
    for i, v in enumerate(row):
        try:
            if v is None:
                converted.append(None)
            elif i in yn_cols:
                if isinstance(v, str):
                    converted.append(1 if v.upper() in ('Y', '1', 'YES') else 0)
                else:
                    converted.append(int(v))
            else:
                if not isinstance(v, str):
                    v = str(v)
                if i in varchar_limits and len(v) > varchar_limits[i]:
                    v = v[:varchar_limits[i]]
                converted.append(v)
        except (UnicodeEncodeError, UnicodeDecodeError, ValueError):
            # 编码异常：转base64或用replace
            converted.append(str(v).encode('utf-8', errors='replace').decode('utf-8'))
    return tuple(converted)


def sync_table_chunked(mysql_cur, mysql_table, oracle_table, total_count, safe_convert=False):
    """ROWNUM分段同步：每段独立查询，避免ORA-01555"""
    mysql_columns, yn_cols, varchar_limits = get_mysql_columns(mysql_cur, mysql_table)

    col_list = ", ".join(f"`{c}`" for c in mysql_columns)
    placeholders = ", ".join(["%s"] * len(mysql_columns))
    oracle_col_names = [c.upper() for c in mysql_columns]
    oracle_cols = ", ".join(f'"{c}"' for c in oracle_col_names)
    insert_sql = f"INSERT INTO `{mysql_table}` ({col_list}) VALUES ({placeholders})"

    convert_fn = convert_row_safe if safe_convert else convert_row_safe  # 都用safe版

    # 清空
    mysql_cur.execute(f"DELETE FROM `{mysql_table}`")
    mysql_conn = mysql_cur.connection
    mysql_conn.commit()

    total = 0
    chunk_idx = 0
    start = time.time()

    while total < total_count:
        # 每段创建新的Oracle连接，避免快照过旧
        oracledb.defaults.fetchlobs = False
        oracle_conn = oracledb.connect(**ORACLE_CONFIG)
        oracle_cur = oracle_conn.cursor()

        low = chunk_idx * CHUNK_SIZE + 1
        high = (chunk_idx + 1) * CHUNK_SIZE

        sql = (
            f'SELECT {oracle_cols} FROM {oracle_table} '
            f'WHERE ROWNUM >= {low} AND ROWNUM <= {high}'
        )
        # Oracle ROWNUM 过滤需要子查询
        sql = (
            f'SELECT * FROM ('
            f'SELECT {oracle_cols}, ROWNUM rn FROM {oracle_table} '
            f'WHERE ROWNUM <= {high}'
            f') WHERE rn >= {low}'
        )

        try:
            oracle_cur.execute(sql)
            rows = oracle_cur.fetchall()
        except Exception as e:
            print(f"    第{chunk_idx+1}段查询失败: {e}", flush=True)
            oracle_cur.close()
            oracle_conn.close()
            # 重试一次
            time.sleep(2)
            continue

        if not rows:
            oracle_cur.close()
            oracle_conn.close()
            break

        # rows 包含 rn 列，去掉最后一列
        rows = [r[:-1] for r in rows]

        batch = [convert_fn(row, yn_cols, varchar_limits) for row in rows]
        mysql_cur.executemany(insert_sql, batch)
        mysql_conn.commit()

        total += len(batch)
        chunk_idx += 1
        pct = total * 100 // total_count
        elapsed = time.time() - start
        speed = total / elapsed if elapsed > 0 else 0
        print(f"    第{chunk_idx}段: +{len(batch):>5} 行 (累计 {total}/{total_count}  {pct}%  {speed:.0f}行/s)", flush=True)

        oracle_cur.close()
        oracle_conn.close()

    return total


def main():
    tables_to_fix = [
        ("ods_dm_sku", "ODS.ODS_DM_SKU", 140007, False),
        ("ods_dm_trial_report", "ODS.ODS_DM_TRIAL_REPORT", 2522762, True),
    ]

    # 支持参数指定
    if len(sys.argv) > 1:
        names = set(sys.argv[1:])
        tables_to_fix = [t for t in tables_to_fix if t[0] in names]

    mysql_conn = pymysql.connect(**MYSQL_CONFIG)
    mysql_cur = mysql_conn.cursor()

    for mysql_table, oracle_table, total_count, safe in tables_to_fix:
        print(f"\n>> {mysql_table} ({total_count} 行)", flush=True)
        print("-" * 50, flush=True)
        t0 = time.time()
        try:
            count = sync_table_chunked(mysql_cur, mysql_table, oracle_table, total_count, safe)
            elapsed = time.time() - t0
            print(f"  OK  {mysql_table}: {count} 行  {elapsed:.1f}s", flush=True)
        except Exception as e:
            print(f"  FAIL {mysql_table}: {e}", flush=True)

    mysql_cur.close()
    mysql_conn.close()


if __name__ == "__main__":
    main()
