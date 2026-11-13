"""模型加载单例：embedding 编码器 + 意图类目中心向量"""
import json
import threading

from .config import MODEL_NAME, DEVICE, DEFAULT_INTENT_SEEDS
import numpy as np


class ModelHolder:
    def __init__(self):
        self._model = None
        self._seed_signature = None
        self._intent_centers = {}
        self._intent_codes = []
        self._lock = threading.Lock()
        self._error = None

    @property
    def error(self):
        return self._error

    @property
    def loaded(self):
        return self._model is not None

    @property
    def dim(self):
        if not self._model:
            return 0
        # sentence-transformers 新版更名 get_embedding_dimension，旧版为 get_sentence_embedding_dimension
        for name in ("get_embedding_dimension", "get_sentence_embedding_dimension"):
            fn = getattr(self._model, name, None)
            if fn is not None:
                return fn()
        return 0

    def load(self, intent_seeds: dict = None):
        """加载编码器并计算意图类目中心向量（进程内一次）"""
        with self._lock:
            if self._model is not None:
                return
            try:
                from sentence_transformers import SentenceTransformer
                self._model = SentenceTransformer(MODEL_NAME, device=DEVICE)
                self._rebuild_centers(intent_seeds or DEFAULT_INTENT_SEEDS)
            except Exception as e:  # 模型加载失败时服务降级，/health 暴露 error
                self._error = str(e)
                raise

    def _rebuild_centers(self, intent_seeds: dict):
        """意图类目中心向量 = 类目全部触发样例句向量的均值（L2 归一化后）"""
        centers = {}
        codes = []
        for code, seeds in intent_seeds.items():
            if not seeds:
                continue
            vectors = self._model.encode(seeds, normalize_embeddings=True)
            center = np.mean(np.array(vectors), axis=0)
            norm = np.linalg.norm(center)
            if norm > 0:
                center = center / norm
            centers[code] = center
            codes.append(code)
        self._intent_centers = centers
        self._intent_codes = codes

    def reload_intent_seeds(self, intent_seeds: dict):
        """运营更新意图配置后热重建中心向量
        种子未变化时跳过（Java 每次分类都随请求下发种子，重建 ~60 条编码必须去重）"""
        with self._lock:
            if self._model is None:
                return False
            signature = hash(json.dumps(intent_seeds, sort_keys=True, ensure_ascii=False))
            if signature == self._seed_signature:
                return False
            self._rebuild_centers(intent_seeds)
            self._seed_signature = signature
            return True

    def encode(self, texts):
        return self._model.encode(texts, normalize_embeddings=True)

    def classify(self, text: str, top_k: int = 3):
        """意图分类：query 向量与各类目中心向量余弦相似度（向量已归一化，内积即余弦）"""
        query_vec = self.encode([text])[0]
        scores = []
        for code in self._intent_codes:
            score = float(np.dot(query_vec, self._intent_centers[code]))
            scores.append({"intent_code": code, "score": round(score, 4)})
        scores.sort(key=lambda x: x["score"], reverse=True)
        return {
            "intent_code": scores[0]["intent_code"] if scores else None,
            "score": scores[0]["score"] if scores else 0.0,
            "scores": scores[:top_k],
        }

    def rerank(self, query: str, documents: list, top_n: int = None):
        """语义重排 baseline：query-doc embedding 余弦相似度（cross-encoder 微调为 P2）"""
        if not documents:
            return []
        doc_vecs = self.encode(documents)
        query_vec = self.encode([query])[0]
        scored = [
            {"index": i, "document": doc, "score": round(float(np.dot(query_vec, doc_vecs[i])), 4)}
            for i, doc in enumerate(documents)
        ]
        scored.sort(key=lambda x: x["score"], reverse=True)
        return scored[: top_n if top_n else len(scored)]


holder = ModelHolder()
