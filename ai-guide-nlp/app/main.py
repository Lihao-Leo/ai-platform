"""ai-guide-nlp FastAPI 入口"""
from contextlib import asynccontextmanager
from typing import List, Optional

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

from .config import MODEL_NAME, DEFAULT_INTENT_SEEDS, MILVUS_URI, MILVUS_COLLECTION
from .models import holder


@asynccontextmanager
async def lifespan(app: FastAPI):
    # 启动即加载模型（CPU 数秒级）；失败不阻断进程，/health 暴露 error
    try:
        holder.load()
    except Exception:
        pass
    yield


app = FastAPI(title="ai-guide-nlp", version="1.0.0", lifespan=lifespan)


class EmbeddingRequest(BaseModel):
    input: str = Field(..., min_length=1, max_length=2048, description="待编码文本")
    model: Optional[str] = None


class EmbeddingData(BaseModel):
    object: str = "embedding"
    index: int = 0
    embedding: List[float]


class EmbeddingResponse(BaseModel):
    object: str = "list"
    model: str
    data: List[EmbeddingData]
    dim: int


class IntentCandidate(BaseModel):
    intent_code: str
    intent_name: str = ""
    seeds: List[str] = Field(default_factory=list, description="类目触发样例句（配置驱动）")


class IntentClassifyRequest(BaseModel):
    text: str = Field(..., min_length=1, max_length=500)
    candidates: Optional[List[IntentCandidate]] = None
    top_k: int = 3


class RerankRequest(BaseModel):
    query: str = Field(..., min_length=1, max_length=500)
    documents: List[str] = Field(..., max_length=50)
    top_n: Optional[int] = None


@app.get("/health")
def health():
    return {
        "status": "UP" if holder.loaded else "DEGRADED",
        "model": MODEL_NAME,
        "dim": holder.dim,
        "error": holder.error,
    }


@app.post("/v1/embeddings", response_model=EmbeddingResponse)
def embeddings(req: EmbeddingRequest):
    _ensure_loaded()
    vector = holder.encode([req.input])[0]
    return EmbeddingResponse(
        model=MODEL_NAME,
        data=[EmbeddingData(embedding=[float(x) for x in vector])],
        dim=len(vector),
    )


@app.post("/v1/intent/classify")
def intent_classify(req: IntentClassifyRequest):
    _ensure_loaded()
    # 类目样例随请求下发（配置驱动）：与 Java 规则缓存里的意图配置同源
    if req.candidates:
        seeds = {c.intent_code: (c.seeds or [c.intent_name]) for c in req.candidates}
        holder.reload_intent_seeds(seeds)
    result = holder.classify(req.text, top_k=req.top_k)
    threshold = 0.5
    result["fallback"] = bool(result["score"] < threshold)
    return result


@app.post("/v1/rerank")
def rerank(req: RerankRequest):
    _ensure_loaded()
    return {"results": holder.rerank(req.query, req.documents, req.top_n)}


@app.post("/admin/reload-intent-seeds")
def reload_intent_seeds(seeds: dict):
    """运营更新意图配置后由 Java 侧调用，热重建类目中心向量"""
    _ensure_loaded()
    merged = {**DEFAULT_INTENT_SEEDS, **(seeds or {})}
    return {"rebuilt": holder.reload_intent_seeds(merged)}


def _ensure_loaded():
    if not holder.loaded:
        raise HTTPException(status_code=503, detail=f"model not loaded: {holder.error}")
