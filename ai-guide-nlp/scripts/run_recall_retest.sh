#!/usr/bin/env bash
# recall 复测：索引选型定稿前最后一步（首轮对拍真值缺陷已修复为全量对拍）
# 用法：bash ai-guide-nlp/scripts/run_recall_retest.sh
# 预计总耗时 ~70 分钟（10w 约 16 分钟 + 100w SQ8 约 50 分钟），全程日志 recall_retest_*.log
set -uo pipefail

cd "$(dirname "$0")/.." || exit 1          # 切到 ai-guide-nlp
PY=${PYTHON:-.venv/bin/python}
[ -x "$PY" ] || PY=python3
LOG="recall_retest_$(date +%Y%m%d_%H%M%S).log"
exec > >(tee -a "$LOG") 2>&1

step() { echo; echo "=========================================================="; echo "  $1"; echo "=========================================================="; }

step "1/2 10w HNSW（ef=64/128）+ 全量 recall 对拍——约 16 分钟"
"$PY" scripts/benchmark_milvus.py --num 100000 --dim 1024 --recall || { echo "❌ 失败，终止"; exit 1; }

step "2/2 100w IVF_SQ8（nprobe=32/128）+ 全量 recall 对拍——约 50 分钟，请勿中断"
"$PY" scripts/benchmark_milvus.py --num 1000000 --dim 1024 --index ivf_sq8 --recall || { echo "❌ 失败，终止"; exit 1; }

echo
echo "复测完成，日志：ai-guide-nlp/$LOG"
echo "决策规则：SQ8 recall@10 >= 0.95 → 生产索选定 IVF_SQ8（千万级单机 32GB）；0.90~0.95 → 调大 nprobe 复测；<0.90 → 回 HNSW + 分布式。"
echo "回到 Claude 说'跑完了'，我读日志定稿索引选型并同步 Java 配置与飞书文档。"
