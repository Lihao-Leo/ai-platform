# ai-guide-server — AI 导购目标态链路服务

基于《AI 导购助手平台架构设计方案》v2.0（目标态零基重设计）实现的 T0+T1 阶段链路服务。

**Java + Python 双栈**：Java 承载业务编排/治理/审计（本服务）；NLP/模型推理在 Python 侧
（`../ai-guide-nlp`，FastAPI：embedding / 意图小分类 / rerank 占位），全部经 HTTP 接口对接。

```
企微后台 → ai-gateway(/api/guide/**) → 本服务 /ai/guide
                                        ├─ L1 接入网关：限流/幂等/敏感词(DB配置+热生效)/A·B·C 分级
                                        ├─ L2 理解层：意图(规则词典优先→Python小分类兜底)/槽位/多轮改写（零 LLM）
                                        ├─ L3 检索层：ES 硬过滤 + Milvus 语义(真embedding) → RRF 融合（只产候选 ID）
                                        ├─ L3.5 事实核验：批量回源/字段级 TTL 缓存/剔除/facts 包（核心新增）
                                        ├─ L4 生成对接：Dify 4 节点工作流（唯一 LLM 调用点）
                                        └─ 输出治理：数值溯源/禁提检测 → 降级阶梯 L0~L5
```

## 五条铁律的代码落点

| 铁律 | 落点 |
|---|---|
| R1 流量漏斗（L1~L3 禁 LLM） | LLM 仅在 `GenerateBiz`；A 类 FAQ 直答零 LLM；治理重试为唯一例外（`guide.governor.retry-enabled` 开关） |
| R2 检索只产候选 | `Candidate` 仅 {sourceId, sourceType, score, snippet}，无任何动态事实字段 |
| R3 动态事实禁入索引 | ES 的 status/store_scope 仅作召回硬过滤（保守口径），答案一律以 L3.5 回源快照为准 |
| R4 事实必回源核验 | `FactsVerifyService` + `FactsCacheService`（价格 60s/库存 30s/上下架 300s/档期边界 10min 强制回源）；`ews_ai_message_fact` 审计覆盖率 100% |
| R5 Dify 只编排表达 | `DslLintService` 发布门禁：LLM=1、检索=0、HTTP=0、节点≤6 |

## 快速开始（本地冒烟，mock 全开）

```bash
# 0. 依赖中间件：MySQL（UAT）+ Redis（本地 docker）
docker run -d --name guide-redis -p 16379:6379 redis:7-alpine

# 1. 建表（UAT ai_uat_db 库，6 张表 + 种子数据）
mysql -h 127.0.0.1 -u ai_uat_db -p ai_uat_db < deploy/sql/init.sql

# 2. 启动（JDK 11~17；JDK17 需 add-opens 因 apollo-client 1.7 的 cglib）
mvn -pl ai-guide-server-web spring-boot:run -Dspring-boot.run.profiles=local \
  "-Dspring-boot.run.jvmArguments=--add-opens java.base/java.lang=ALL-UNNAMED"

# 3. 冒烟
# A 类 FAQ 直答（零 LLM）
curl -X POST localhost:9006/ai/guide/v1/chat -H 'Content-Type: application/json' \
  -d '{"messageId":"m1","sessionId":"s1","userId":"u1","storeCode":"S001","content":"你好"}'
# B 类检索（无动态事实）
curl ... -d '{"messageId":"m2",...,"content":"推荐一款保湿面霜"}'
# C 类核验全链路
curl ... -d '{"messageId":"m3",...,"content":"P001 现在多少钱","mentionedSkuIds":["P001"]}'
# 核验直调 / DSL 检查 / 规则热生效
curl -X POST localhost:9006/ai/guide/v1/facts/verify -d '{"ids":["P001","P003","A001"],"storeCode":"S001"}'
curl -X POST localhost:9006/ai/guide/dify-dsl/lint -d '{"dslYaml":"..."}'
curl -X POST localhost:9006/ai/guide/ops/rule/refresh
```

## mock/真实切换（`guide.mock.*`）

| 开关 | false 时 |
|---|---|
| `dify` | 真实 Dify workflow/run（`dify.workflow.*`） |
| `es` / `milvus` | 真实 HLRC 检索（`es.*`）/ Milvus search（`milvus.*`） |
| `embedding` | OpenAI 兼容 /v1/embeddings（`embedding.api.*`） |
| `product/price/stock/activity` | 四类批量事实接口（`fact.api.*`，契约见 `AbstractHttpFactClient` 注释） |

- `guide.chaos.*`：故障注入（dify-fail/verify-fail/retrieval-fail），验证降级阶梯 L1/L3/L4。
- Mock 样例数据见 `MockFactDataHolder`：P003 下架 / P004 库存0调货 / P006 无价格禁提 / P007 仅S002有售 / A003 已结束。

## 测试与验收

```bash
mvn test                    # 74 个单测（意图/槽位/RRF/核验剔除/UNKNOWN/治理/降级/DSL/幂等…）
bash ../ai-platform-harness/ai-coding/scripts/check-harness.sh .   # 规范扫描（Critical=0）
```

## 已知取舍

1. **串行双路召回**：harness 禁主链路 `CompletableFuture.get()`，ES→Milvus 串行（合计 <L3 280ms 预算）。
2. **forbidden_topics 全局禁提**：批次内任一商品价格缺失即整条回复禁提价格（保守正确；商品级禁提为后续优化）。
3. **链路追踪**：现状 SkyWalking agent + MDC traceId + `StageTracer` 结构化日志（`TRACE_STAGE`）+ 响应体 stages；`guide.otel.*` 预留，T1 接 OTel+Langfuse 时只换实现。
4. **JDK17 本地启动**需 `--add-opens java.base/java.lang=ALL-UNNAMED`（apollo-client 1.7 内嵌 cglib 限制；生产基础镜像 JDK11 无此问题）。
