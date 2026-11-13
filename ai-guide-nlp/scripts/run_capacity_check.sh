#!/usr/bin/env bash
# 容量演进清单一键执行器（在 Mac 上运行；Claude 沙箱无法直达本机 Milvus/Ollama，故由本脚本落地）
# 用法：bash ai-guide-nlp/scripts/run_capacity_check.sh
# 可选：FORCE=1 跳过预检硬失败；SKIP_SQ8=1 跳过量化对照
# 全程日志写入 ai-guide-nlp/bench_results_<时间戳>.log
set -uo pipefail

cd "$(dirname "$0")/.." || exit 1          # 切到 ai-guide-nlp
PY=${PYTHON:-.venv/bin/python}
[ -x "$PY" ] || PY=python3
LOG="bench_results_$(date +%Y%m%d_%H%M%S).log"
exec > >(tee -a "$LOG") 2>&1

step() { echo; echo "=========================================================="; echo "  $1"; echo "=========================================================="; }

step "0/5 预检：Docker 内存/磁盘 + Ollama bge-m3"
MEM_BYTES=$(docker info --format '{{.MemTotal}}' 2>/dev/null || echo 0)
MEM_GB=$(( MEM_BYTES / 1024 / 1024 / 1024 ))
echo "Docker VM 内存: ${MEM_GB}GB（要求 >=12GB）"
if [ "$MEM_GB" -lt 11 ] && [ "${FORCE:-0}" != "1" ]; then
  echo "❌ Docker Desktop → Settings → Resources → Memory 调到 12GB 后重跑；确有理由可 FORCE=1 继续。"
  exit 1
fi
DISK_KB=$(docker run --rm alpine df -k / 2>/dev/null | awk 'NR==2{print $4}')
if [ -n "$DISK_KB" ]; then
  DISK_GB=$(( DISK_KB / 1024 / 1024 ))
  echo "Docker VM 磁盘可用: ~${DISK_GB}GB（要求 >=12GB，100w@1024 需约 10GB）"
  if [ "$DISK_GB" -lt 12 ] && [ "${FORCE:-0}" != "1" ]; then
    echo "❌ 磁盘不足：先 docker system prune 清理镜像，或 Settings → Resources 调大虚拟磁盘；确有理由可 FORCE=1 继续。"
    exit 1
  fi
else
  echo "（跳过磁盘检查：alpine 容器不可用）"
fi
"$PY" - <<'PYEOF' || { echo "❌ Ollama bge-m3 不可用：确认 ollama serve 在跑且已 ollama pull bge-m3"; exit 1; }
import json, urllib.request
req = urllib.request.Request(
    "http://127.0.0.1:11434/v1/embeddings",
    data=json.dumps({"model": "bge-m3", "input": ["ping"]}).encode(),
    headers={"Content-Type": "application/json"})
v = json.load(urllib.request.urlopen(req, timeout=30))["data"][0]["embedding"]
assert len(v) == 1024, f"bge-m3 维度异常: {len(v)}"
print(f"Ollama bge-m3 OK, dim={len(v)}")
PYEOF

step "1/5 重建 v2 集合（Ollama bge-m3 1024 维）"
"$PY" scripts/init_milvus.py || { echo "❌ init 失败，终止"; exit 1; }

step "2/5 10w 冒烟基准 + 召回率对拍"
"$PY" scripts/benchmark_milvus.py --num 100000 --dim 1024 --recall || { echo "❌ 10w 基准失败，终止"; exit 1; }

step "3/5 100w 实测（HNSW）——最长约 30 分钟，请勿中断"
"$PY" scripts/benchmark_milvus.py --num 1000000 --dim 1024 || { echo "❌ 100w 基准失败，终止"; exit 1; }

if [ "${SKIP_SQ8:-0}" != "1" ]; then
  step "4/5 100w 实测（IVF_SQ8 量化对照，给千万级生产选型用）"
  "$PY" scripts/benchmark_milvus.py --num 1000000 --dim 1024 --index ivf_sq8 \
    || echo "⚠️ SQ8 对照失败（不影响主结论）"
fi

step "5/5 完成"
echo "判读口径：HNSW 检索 P95 < 50ms 达标；recall@10 >= 0.95 达标；外推表看 1000w 行选生产形态。"
echo "全部结果已存 ai-guide-nlp/$LOG —— 回到 Claude 说'跑完了'，我来读日志判读。"
