# ai-guide-nlp — AI 导购 NLP 能力服务

导购链路的 NLP/ML 能力层（Python/FastAPI），由 Java 侧（ai-guide-server）经 HTTP 调用。
职责边界：**无业务状态、无业务规则**，只提供模型推理能力；所有"规则+小模型"中的小模型部分都在这里。

## 接口

| 接口 | 用途 | 对应铁律 |
|---|---|---|
| `GET /health` | 存活检查（含模型加载状态） | — |
| `POST /v1/embeddings` | 文本向量编码（OpenAI 兼容协议，Java `HttpEmbeddingClient` 直接可用） | R1 允许：编码器模型非 LLM |
| `POST /v1/intent/classify` | 意图小分类：query 与意图类目中心向量余弦相似度（非 LLM） | R1 允许：L2"规则+小模型"的小模型部分 |
| `POST /v1/rerank` | 语义重排 baseline（embedding 相似度版；cross-encoder 微调为 P2） | R1 允许 |

## 模型

- 默认 `BAAI/bge-small-zh-v1.5`（512 维，中文，CPU 实时）。通过 HF 镜像下载：
  `HF_ENDPOINT=https://hf-mirror.com`
- 可用环境变量覆盖：`NLP_MODEL_NAME`、`NLP_DEVICE`（cpu/mps）、`NLP_PORT`

## 本地启动

```bash
cd ai-guide-nlp
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt -i https://pypi.tuna.tsinghua.edu.cn/simple
# torch 单独装 CPU 版（更小）：
pip install torch --index-url https://download.pytorch.org/whl/cpu
HF_ENDPOINT=https://hf-mirror.com uvicorn app.main:app --host 0.0.0.0 --port 8000
```

## Milvus 初始化（建 collection + 样例灌数）

```bash
python scripts/init_milvus.py   # 读取 MILVUS_URI（默认 http://host.docker.internal:19530）
```

建 `guide_sku_activity` collection（id/source_type/snippet/embedding, IP 度量），
并将样例 SKU/活动（与 Java MockFactDataHolder 同源的数据）真实向量化灌入。
真实数据后续由知识生产线（ai-knowledge-server）按同一 schema 接管。
