#!/usr/bin/env bash
# =====================================================================
# UAT → 本地 MySQL 源数据迁移（数仓源表）
# 前提：VPN/网络可达 127.0.0.1:3306；本机已有 /opt/homebrew/opt/mysql-client/bin/mysql(dump)
# 范围：当前启用配置(22/50)引用的数仓源表 + 富化维表
#       如需迁移全部 16 个配置的数据源，向 TABLES 追加对应表名
# 执行后动作（自动）：DROP 本地反推表 → 导入 UAT 真实结构+数据 → 重置同步产物
# 迁移后手动步骤：重启/触发同步 POST :9005/ai/knowledge/sync-record/sync
#                （Milvus/ES 随同步双写刷新；如需兜底再调 /milvus/republish?configId=22）
# =====================================================================
set -euo pipefail

UAT_HOST="127.0.0.1"
UAT_PORT="3306"
UAT_USER="ai_uat_db"
UAT_PASS="CHANGE_ME_MYSQL_UAT"
UAT_DB="ai_uat_db"

L_HOST="127.0.0.1"
L_PORT="3306"
L_USER="root"
L_PASS="CHANGE_ME_LOCAL_DB"
L_DB="ews_ai"

MYSQL_BIN="/opt/homebrew/opt/mysql-client/bin"
DUMP="$MYSQL_BIN/mysqldump"
MYSQL="$MYSQL_BIN/mysql"

# 迁移的源表清单（按启用配置的 query_sql/enrich 引用维护）
TABLES="ods_dm_promotion ods_dm_promotion_tag ads_product_v dim_organization"

echo "==> 1/4 连通性检查"
$MYSQL -h "$UAT_HOST" -P "$UAT_PORT" -u"$UAT_USER" -p"$UAT_PASS" "$UAT_DB" \
  --connect-timeout=8 -N -e "SELECT 1" >/dev/null 2>&1 || { echo "UAT 不可达，请先恢复网络"; exit 1; }
$MYSQL -h "$L_HOST" -P "$L_PORT" -u"$L_USER" -p"$L_PASS" "$L_DB" \
  --connect-timeout=5 -N -e "SELECT 1" >/dev/null 2>&1 || { echo "本地 MySQL 不可达"; exit 1; }

echo "==> 2/4 导出 UAT 源表（结构+数据）"
DUMP_FILE="/tmp/uat_ods_dump.sql"
$DUMP -h "$UAT_HOST" -P "$UAT_PORT" -u"$UAT_USER" -p"$UAT_PASS" "$UAT_DB" \
  --no-tablespaces --skip-lock-tools --skip-lock-tables \
  --set-gtid-purged=OFF --default-character-set=utf8mb4 \
  $TABLES > "$DUMP_FILE" 2>/dev/null || \
$DUMP -h "$UAT_HOST" -P "$UAT_PORT" -u"$UAT_USER" -p"$UAT_PASS" "$UAT_DB" \
  --no-tablespaces --skip-lock-tables --default-character-set=utf8mb4 \
  $TABLES > "$DUMP_FILE"
echo "    dump -> $DUMP_FILE ($(du -h "$DUMP_FILE" | cut -f1))"

echo "==> 3/4 导入本地（先删 Milvus 反推的近似表）"
$MYSQL -h "$L_HOST" -P "$L_PORT" -u"$L_USER" -p"$L_PASS" "$L_DB" \
  -e "SET FOREIGN_KEY_CHECKS=0; DROP TABLE IF EXISTS ods_dm_promotion, ods_dm_promotion_tag, ads_product_v, dim_organization; SET FOREIGN_KEY_CHECKS=1;" \
  2>/dev/null
$MYSQL -h "$L_HOST" -P "$L_PORT" -u"$L_USER" -p"$L_PASS" "$L_DB" \
  --default-character-set=utf8mb4 < <(grep -vE "^SET @@GLOBAL.GTID_PURGED" "$DUMP_FILE")

echo "==> 4/4 重置同步产物（下次同步全量重新入 Milvus/ES）"
$MYSQL -h "$L_HOST" -P "$L_PORT" -u"$L_USER" -p"$L_PASS" "$L_DB" \
  -e "SET FOREIGN_KEY_CHECKS=0;
      TRUNCATE TABLE ews_ai_knowledge_chunk_mapping;
      TRUNCATE TABLE ews_ai_knowledge_document_mapping;
      SET FOREIGN_KEY_CHECKS=1;
      DELETE FROM ews_ai_knowledge_sync_record;" 2>/dev/null

echo "==> 完成。后续："
echo "    1) 重启或触发：curl -X POST http://localhost:9005/ai/knowledge/sync-record/sync"
echo "    2) 同步完成校验：Milvus/ES 数据量、ews_ai_knowledge_chunk_mapping 行数"
echo "    3) 兜底补发：curl -X POST 'http://localhost:9005/ai/knowledge/milvus/republish?configId=22'"
