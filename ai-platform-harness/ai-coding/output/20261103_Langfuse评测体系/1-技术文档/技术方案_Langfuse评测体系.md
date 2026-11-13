# 技术方案：ai-guide-server Langfuse 评测体系改造

> 归档日期：2026-11-03 ｜ 状态：T0/T1/T2 已实施（2026-11-04，实测见 §8.4）；T3 待判官选型+人工标注；T4 待启动

---

## 8.4 实施与验证记录（2026-11-04）

**首轮修复循环成果（评测体系抓到的真实 bug，baseline → 修复后）**：

| 指标 | baseline (10月) | 修复后 (post-fix-v1) | 修复项 |
|------|------|------|--------|
| 意图准确率 | 56.57% | **84.79%** (+28.2pp) | FAQ ES 变体匹配无条件阈值 → "这个还有货吗"误命中"可以退货吗"直达退货话术（44条系统性错分根因）；加 score≥0.9 + 字符包含率≥0.4 双守卫 |
| 检索命中率 | 56.57% | **94.01%** (+37.4pp) | ① ES status 过滤 term("ON_SALE") 与本地数据（中文枚举/空值 17.6万条）不符 → SKU 通道恒 0 命中；翻转为排除式 mustNot(OFF_SALE/已结束/已暂停)，兼容双约定 ② 种子假 ID 映射真实 ads 商品（24 换 ID / 25 禁用） |
| 回归门禁 | — | 已生效 | /eval/regression 判定 BLOCK（意图绝对线 95% 未达，如实反映） |

**残余失败可解释（环境限制非代码缺陷）**：意图错分残余多为 →CHAT_CHITCHAT（本地 NLP 服务 8010 未启动，关键词 miss 后无语义兜底）；retrieval 类 L0 率 1%（本地 fact mock 只覆盖 mock SKU，真实 ads ID 核验熔断）。

**新增能力**：/eval/sync（投影同步 217/217 ✓，langfuse_item_id 全量回写）、/eval/run?runName=（Run+Score 回写，软依赖降级验证 ✓）、/eval/regression（门禁 ✓）、L1/L2/L3/L3.5/L3-RERANK/L4 全 stage businessData 契约、差评上报 /feedback/report。

**本地 Langfuse 基础设施待修（阻断 Score/Run/新 trace 入库）**：v4 摄取链路依赖 minio，`milvus-minio` 容器 8 天前退出（exit 128）离网，"minio" 主机名解析失败 → blob 上传 500；且该版 dataset-runs API 未暴露（404/405，dataset-item 单体端点仅支持 DELETE，投影已改删除重建策略）。修复（需用户执行）：`docker network disconnect infra_default milvus-minio && docker network connect --alias minio infra_default milvus-minio`，或 `docker compose -f /Users/lylb/docker/docker-compose.yml up -d minio` 重正别名。修复后重跑 /eval/run 即可补全 Score 投影。

**已知版本坑（已适配）**：dataset-items GET 的 datasetId 过滤参数不生效（客户端按 datasetName 过滤）；JDK HttpURLConnection 不支持 PATCH（且本版该端点 405，弃用更新改删除重建）。
> 关联代码：`ai-guide-server`（导购问答服务）

---

## 一、项目概述

### 1.1 背景与现状问题

ai-guide-server 已建成「线上 trace 采集 → 候选池人工审核 → 离线跑批评测 → 报告聚合」的评测闭环（`EvalCollectorService` / `EvalRunnerService` / `gen_eval_cases.py`）。评审发现以下问题：

| # | 问题 | 位置 | 影响 |
|---|------|------|------|
| P1 | 采样策略 SQL 是 **AND 不是 OR**：默认参数下查询条件为 `latency>=3000 AND turn_count>=3 AND degrade_level<>'L0'`，三条策略取交集 | `EvalCollectorService.java:113` | RANDOM 随机采样只在极端子集内抽，失去代表性；正常的多轮/慢查询 trace 永远进不了候选池 |
| P2 | 一批评测用例**共享同一 sessionId** | `EvalRunnerService.java:142` | QueryRewrite/会话上下文跨用例串味；评测 trace 带高 turnCount 回流 trace 表并被再采集，评测集自我污染 |
| P3 | **只测链路行为，不测答案质量**：指标只有意图精确匹配/候选到达/关键词 contains/L0 率 | `EvalRunnerService.java:83-105` | 幻觉、答非所问等核心质量风险完全无度量 |
| P4 | span 的 businessData 只有 `budgetMs/overBudget`，**候选、意图、facts、剔除原因等业务数据未上报** | `ChatBiz.java:173-179` | Langfuse 侧无法做分阶段归因与检索指标计算 |
| P5 | `LangfuseClient` 注入但未使用，注释声称"从 Langfuse 拉 trace"，实现读本地表 | `EvalCollectorService.java:66` / `EvalCollectorController.java:20` | 设计与实现脱节 |
| P6 | 负反馈（差评）采集有参数无实现；且**无反馈数据表** | `EvalCollectorService.collect()` | 最有价值的 ground truth 信号缺失 |
| P7 | 评测结果只落本地表，**无实验对比能力**（prompt/召回参数/模型换版前后无法对齐比较） | `EvalController` | 回归靠人肉翻 batchId |

### 1.2 业界参照

本方案对标三家公开实践 + Langfuse 平台能力：

**① DoorDash《Building Ask DoorDash (Part 3): Evaluation》（2026-06）** —— 与本项目同构（电商多轮导购/客服 agent）：
- **评测结构镜像运行时架构**：多 agent 系统按层评测——路由在 Orchestrator 层测、护栏在全流程测、能力在各领域 agent 测。对应本项目：意图/改写在 L2 测、检索在 L3 测、核验在 L3.5 测、生成在 L4 测。
- **Rubric 二值化**：每条判据是二元判定（pass/fail），先做 eligibility 判定（该判据是否适用本会话），再聚合成会话分。离线另跑 scenario 专属 checklist，降低方差。
- **判据视图裁剪（transcript builder）**：每个判据只看它需要的证据切片（忠实度判据只看"回答+工具返回"，多样性判据只看"推荐集+原始请求"），从 OTel trace 重组，剔除无信号内容。
- **Judge 与人工校准**：LLM judge 先对人工标注集算 precision/recall/F1，达标后才采信；rubric 演进后重新校准。人工只做三件事：定义 rubric、标校准集、审计 judge。
- **线上线下同一套 rubric + 同一 judge**：离线结论才可外推到线上。
- 效果：质量信号从每天 ~1 条员工反馈扩大到 2000 条自动评分会话/日；全量回归从 6 小时人工压到 20 分钟；模型迁移（降低 35% 延迟）靠离线评测去风险。

**② DoorDash《A Simulation and Evaluation Flywheel》（2026-01）**：
- **飞轮**：发现问题 → 写二值评测捕获该失败模式 → 基线通过率 → 改 prompt/工具 → 重跑 → 达到 exit criteria → 全量 guardrail 评测 → A/B 上线 → 线上用同一评测监控。
- **模拟用户 + fixture**：LLM 扮演顾客生成多轮对话；外部状态（订单、库存）用**录制回放 fixture 冻结**，保证同一场景每次跑结果可比——"环境不受控，分数测的是噪声"。
- **Generator-verifier gap**：生成答案难，但验证"是否违反某条具体策略"是简单二值任务，LLM 判官因此可信，且校准给出确定性精度。
- 效果：上下文工程改造使模拟环境幻觉率降 90% 并延续到线上；200+ 段对话 5 分钟跑完。

**③ Airbnb 三层评测框架**：
- 第一层程序化断言（确定性规则）→ 第二层 LLM judge（语义判定）→ 第三层人工评审（rubric 定义/校准/抽审）。
- 关键告诫：**先读 50~100 条真实失败输出再写 evaluator**，否则评测度量的是作者臆想的失败模式。

**④ Langfuse 平台**：
- 官方实践：**确定性检查全部用代码 evaluator，LLM judge 只留给语义判据**；cheap code pre-check 先行、judge 兜底。
- Dataset / Dataset Run / Score 三件套替代自建评测集表+结果表；**测试集得分与线上得分的 gap 是发现评测集覆盖缺口**的信号。
- SDK 跑实验（fetch dataset → 逐条执行 → trace 关联 datasetItemId → flush）→ 已配置的 judge 自动对 run 产物打分。

### 1.3 设计原则（从业界提炼）

1. **评测结构镜像链路结构**：每个 stage 在自己的 span 上评测，证据落在 span 里。
2. **判据二值化 + eligibility**：judge 输出 pass/fail + 理由，先判适用性再判分；拒绝打虚分。
3. **判据视图裁剪**：每个判据只消费它声明的证据切片，不喂全量 trace。
4. **judge 必须校准**：与人工标注对齐（P/R/F1 ≥ 0.85）才可采信；rubric 变更即重校准。
5. **线上线下同一套判据与 judge**。
6. **环境受控**：评测请求独立会话、标记来源、排除自采样；检索用例 golden 数据固定。
7. **确定性规则先行，LLM judge 兜底**，人工只做 rubric/校准/审计。

### 1.4 改造目标

| 目标 | 现状 | 目标值 |
|------|------|--------|
| 答案质量度量 | 无 | faithfulness/relevance judge 覆盖全部评测跑批 + 线上抽样 [目标值待评审] |
| 检索可归因 | 只有"到达即命中" | recall@K（核验前）/ recall_post_verify / 误杀率三指标分离 |
| 回归效率 | 人肉对比 batchId | `POST /eval/regression` 一键对比 baseline run，输出门禁结论 |
| 线上质量信号 | 定时采样入候选池（且采样失真） | 差评/降级/慢查询/随机四路修复后采样 + 每日 N 条自动 judge |
| 评测集管理 | 本地表（功能不完整：无溯源、无对比） | **业务库保留为主数据** + DatasetSync 单向投影到 Langfuse，获得溯源/实验对比能力，资产不锁定在工具上 |

---

## 二、系统架构

### 2.1 目标态架构

```
                            ┌────────────────────────────────────────────┐
                            │                Langfuse 平台                │
                            │                                            │
   trace-create/span-create │  Traces+Spans    Datasets    Dataset Runs  │
   generation-create ──────▶│  (全链路观测)    (投影,UI只读) (实验对比)    │
                            │                        ▲        ▲          │
   score-create ───────────▶│  Scores (trace/span级)  │        │          │
                            │  Annotation Queues ─────┘        │          │
                            │  LLM-as-judge Evaluators ────────┘          │
                            └───────▲──────────────────▲─────▲────────────┘
                                    │                  │     │ 单向同步(upsert)
┌───────────────────────────────────┴──────────────────┴─────┼─────────────┐
│                          ai-guide-server                    │            │
│                                                             │            │
│  ChatBiz(L1→L2→L3→L3.5→L4→GOVERN)                           │            │
│    └─ StageTracer(扩展: businessData) ──► LangfuseTraceReporter           │
│    └─ TraceLogService ──► RocketMQ ──► ews_ai_trace_log (业务底账,保留)    │
│                                                                          │
│  ews_ai_eval_case(评测集主数据) ◀── DatasetSync(新增,单向 upsert) ─────────┘
│    ▲ 种子导入( JSONL→DB ) + 候选采纳( adopt 只写 DB )                       │
│    │                                                                     │
│  EvalRunnerService(执行器,保留)                                            │
│    ①读 ews_ai_eval_case(enabled=1) → ②逐条独立会话跑 ChatBiz → ③规则断言   │
│    → ④调 JudgeService 语义评分 → ⑤Scores 回写 + dataset-run-item 关联      │
│    → ⑥ews_ai_eval_result 审计快照(照旧)                                   │
│                                                                          │
│  EvalCollectorService(采样器,修复) ──► ews_ai_eval_candidate             │
│    └─ 采纳 ──► ews_ai_eval_case（主数据），经 DatasetSync 投影到 Langfuse   │
│                                                                          │
│  EvalGateService(新增) ──► Run 对比 ──► 门禁结论(放行/阻断)                │
│  JudgeService(新增) ──► rubric 二值判据 ──► 校准报告 ──► 判官模型调用       │
└──────────────────────────────────────────────────────────────────────────┘
```

### 2.2 职责边界

| 职责 | 归属 | 说明 |
|------|------|------|
| trace/span/generation 存储、观测 UI | Langfuse | 通路 B 已有，需补数据契约（见 §四） |
| 评测集**主数据** | 业务库 `ews_ai_eval_case`（保留） | 资产归属本地：启停/审核/审计沿用现有能力，换平台可整体迁移 |
| 评测集投影 + 实验对比 | Langfuse Dataset / Dataset Run | `DatasetSync` **单向同步**（DB→Langfuse，按 case_no upsert）；**Langfuse UI 对评测集数据只读（治理规则）** |
| 评测执行 | 服务端 `EvalRunnerService` | 必须走真实 ChatBiz 链路，Langfuse 不执行评测 |
| 规则断言 | 服务端（代码 evaluator） | 意图精确匹配、recall、误杀、L0 率 |
| 语义评分 | 服务端 `JudgeService` 调判官模型 | rubric 二值判据；Langfuse judge 模板可选作补充 |
| 打分记录与对比 | Langfuse Score + Dataset Run | 替代 `ews_ai_eval_result` 的聚合地位 |
| 采样策略、人工采纳 | 服务端（候选池审核 + Annotation Queue 作为审核视图） | adopt **只写业务库**（主数据），由 DatasetSync 投影到 Langfuse；差评 trace 的 judge 复核辅助人工决策 |
| trace 业务底账 | 本地 `ews_ai_trace_log` | 保留：审计/业务分析/采样兜底，不依赖外部服务 |

### 2.3 涉及模块目录结构（类级变更清单）

```
app/core/ai-guide-server-model/
└── model/
    ├── dto/
    │   └── TraceSpanDTO.java              【不变】businessData 已是 Map
    ├── response/
    │   └── StageCostVO.java               【修改】新增 bizData 字段
    │   └── ChatRequest.java               【修改】新增 source 字段（app/eval/benchmark）
    └── constants/
        └── StageConstants.java            【不变】

app/ai-guide-server-biz/
└── biz/
    ├── trace/
    │   └── StageTracer.java               【修改】trace/record 支持 bizData 重载
    ├── chat/
    │   └── ChatBiz.java                   【修改】①各 stage 填充 businessData
    │                                      ②spans 构建透传 bizData
    │                                      ③响应/trace 带 source
    ├── eval/
    │   ├── EvalRunnerService.java         【重构】见 §6.2 / §7.1
    │   ├── EvalCollectorService.java      【修改】修复 OR 采样/差评采集/排除 eval 流量
    │   ├── EvalGateService.java           【新增】Run 对比 + 门禁判定
    │   └── JudgeService.java              【新增】rubric 二值判据 + 调判官模型 + 校准
    └── feedback/
        ├── FeedbackController.java        【新增】企微侧边栏差评上报入口（web 模块）
        └── FeedbackBiz.java               【新增】落 ews_ai_feedback

app/service/ai-guide-server-integration/
└── integration/langfuse/
    ├── LangfuseClient.java                【实现】Dataset/Run/Score 公共 API（当前空壳）
    └── LangfuseTraceReporter.java         【修改】span 透传 bizData；LLM 调用发 generation-create

deploy/
├── sql/init.sql                           【修改】新增 ews_ai_feedback；ews_ai_eval_result 加 dataset_run_id
└── scripts/gen_eval_cases.py              【修改】输出改为推送 Langfuse Dataset API
```

---

## 三、评测集设计（Langfuse Dataset 体系）

### 3.1 Dataset 划分

| Dataset | 用途 | 来源 | 初始规模（种子已造，见下） | 跑批策略 |
|---------|------|------|------|----------|
| `guide-intent-regression` | 12 类意图回归 | 模板 77 + 边界探针 12，后续 LLM 变体补充至 ~140+ | **88**（hard=9） | 每次发布全量 |
| `guide-retrieval-golden` | 检索/核验专项（带 golden sourceId） | 静态种子 37 条（28 常规 + 9 难例含负样本）；生产环境用 `--from-db` 从 `ads_product_v` 按真实商品重生成（每商品 2 问法，20 商品=40 条起步） | **37 → 40+**（hard=7） | 每次发布全量 |
| `guide-e2e-golden` | 端到端答案质量（带 expectedOutput 要点） | 真实 FAQ 种子 3 条 + 手工场景 26 + 多轮组 4（`turnScript` 标记，整组验证依赖 T4） | **32**（hard=9） | 每次发布全量 |
| `guide-online-mined` | 线上采纳用例（滚动） | 候选池 adopt / Annotation Queue | **0**（上线后滚动增长，不预造） | 按时间窗跑 |

> 种子文件：`ai-guide-server/deploy/scripts/dataset-seeds/*.jsonl`（数据契约 §3.2）；推送：`deploy/scripts/seed_langfuse_datasets.py`（`--dry-run` 校验 / 幂等去重 / `--from-db` 接真实商品表）。种子已对齐真实配置：问法命中 `ews_ai_intent_config` 的 12 类关键词、3 条真实 FAQ、route 规则（动态事实关键词→C 类）；边界探针含敏感词误杀校准（INT-B03）、关键词交叠歧义（INT-B01/B06）、负样本（RET-H09 核验熔断）等真实回归风险点。

### 3.2 DatasetItem 数据契约

```jsonc
// POST /api/public/dataset-items
{
  "datasetName": "guide-retrieval-golden",
  "input": {
    "content": "澜雪小蓝瓶有货吗",
    "storeCode": "S001",
    "mentionedSkuIds": []
  },
  "expectedOutput": "本店有货，现货可自提/包邮（要点式参考答案，judge 用）",
  "metadata": {
    "expectedIntent": "STOCK_CONSULT",
    "expectedSourceIds": ["100234"],
    "expectedKeywords": [],
    "expectedForbidden": ["虚构促销"],          // 可选：judge 合规判据素材
    "category": "retrieval",                    // intent | retrieval | e2e | online
    "source": "trace:1a2b3c",                   // 溯源：template | llm-variant | trace:xxx
    "difficulty": "hard",                       // easy | hard
    "createdAt": "2026-11-03"
  }
}
```

设计要点：
- **主从方向（评审修订）**：`ews_ai_eval_case` 是**主数据**，Langfuse Dataset 是单向同步的**投影**。所有编辑（修答案、启停、标注）发生在业务库侧；**Langfuse UI 对评测集数据只读**，在 UI 里做的任何修改会在下次同步被覆盖——这条治理规则是 DB-master 模式的前提，写入团队规范。
- **`sid = case_no`**：metadata.sid 用业务库 case_no，双向可溯（Langfuse item → 反查 DB 行；DB 行 → 经 langfuse_item_id 关联 run）。
- **`source` 溯源强制**：线上采纳用例必须带 `trace:` 前缀的原始 traceId，发现用例本身有错（如当时答案即幻觉）可反查修复，防止评测集腐烂。
- **`expectedOutput` 逐步补齐**：intent/retrieval 用例可空（规则断言足够），e2e-golden 与差评采纳用例必须补要点式参考答案——这是从"测行为"走向"测结果"的关键。

### 3.3 本地表定位（评审修订：主从反转）

| 现有表/类 | 目标态 | 说明 |
|-----------|--------|------|
| `ews_ai_eval_case` / `EvalCaseDO` | **主数据，保留并扩展** | 新增 `expected_output`、`metadata`（JSON）、`langfuse_item_id`、`langfuse_synced_at` 四列（sid 即 case_no 不另设列）；现有管理接口（增删改/启停）全部保留，成为唯一编辑入口。DDL：`deploy/sql/upgrade-20261104_eval_langfuse.sql`（存量）/ init.sql 追加段（全新） |
| `ews_ai_eval_result` / `EvalResultDO` | **审计快照，保留**，新增 `dataset_run_id` 列 | 聚合对比走 Langfuse Run API；本地行用于审计与追溯，不再承担报告主职责 |
| `ews_ai_eval_candidate` / `EvalCandidateDO` | **保留** | 采样器产物；adopt **只写 `ews_ai_eval_case`**，投影由 DatasetSync 完成（替代原"双写"设计） |
| `ews_ai_trace_log` | **保留** | 业务底账，MQ 通路不动；新增 `source` 列 |

### 3.5 DatasetSync 同步器（新增组件）

| 设计点 | 决策 |
|--------|------|
| 同步方向 | **单向 DB → Langfuse**，业务库是唯一编辑入口 |
| 幂等键 | `metadata.sid = case_no` upsert；已存在则更新 `expectedOutput/metadata`，不存在则创建 |
| 回写 | 创建成功后把 Langfuse `datasetItemId` 回写 `ews_ai_eval_case.langfuse_item_id`（run-item 关联依赖此列） |
| 触发时机 | ① adopt 落库后同步触发；② 管理接口改/启停后同步触发；③ 兜底定时任务（每日全量对账：缺失补推、内容漂移按 DB 覆盖） |
| 对账口径 | DB 为准：`SELECT count(*) FROM ews_ai_eval_case WHERE enabled=1 AND langfuse_item_id IS NULL` = 待同步数；对账命令输出两侧 diff |
| 删除语义 | DB 逻辑删除（is_deleted=1）→ 同步跳过；Langfuse 侧 item 默认保留（历史 run 可溯），可调 delete API 清理 |
| 失败处理 | 同步失败记数告警，**不阻塞评测**（runner 读 DB 不依赖同步；仅 run-item 关联需要 item id，缺失时该条跳过关联并记数） |

> 种子数据通道相应调整：`dataset-seeds/*.jsonl` → **导入 `ews_ai_eval_case`**（`seed_langfuse_datasets.py` 增加 `--to-db` 导入模式）→ DatasetSync 投影到 Langfuse。现有直推 Langfuse 模式降级为本地联调用途。当前已在本地 Langfuse 的 157 条：T2 同步器就绪后以 DB 数据按 sid upsert 覆盖即可（内容一致则幂等），无需手工清理。

### 3.4 数据库设计

**新增表 `ews_ai_feedback`**（差评采集数据源，P6）：

```sql
CREATE TABLE IF NOT EXISTS ews_ai_feedback (
  id            BIGINT PRIMARY KEY,
  trace_id      VARCHAR(64) NOT NULL COMMENT '关联 ews_ai_trace_log.trace_id',
  session_id    VARCHAR(64),
  user_id       VARCHAR(64),
  store_code    VARCHAR(16),
  rating        TINYINT NOT NULL COMMENT '1=差评 -1=赞 0=未评（预留）',
  reason        VARCHAR(255) COMMENT '用户选择的原因标签',
  comment       VARCHAR(500) COMMENT '用户补充说明',
  judge_score   TINYINT COMMENT 'judge 复核结论 1=确认差 0=误判 NULL=未复核',
  create_time   DATETIME NOT NULL,
  UNIQUE KEY uk_feedback_trace (trace_id),
  KEY idx_feedback_create (create_time)
) COMMENT '用户反馈（侧边栏上报）';
```

**Redis Key 设计**：

| Key | 类型 | TTL | 用途 |
|-----|------|-----|------|
| `guide:eval:judge:calib:{criterion}` | String(JSON) | 永久 | 各判据最近一次校准报告（P/R/F1、样本量、校准时间） |
| `guide:eval:gate:baseline` | String(JSON) | 永久 | 当前 baseline run 标识与各指标基线值 |
| `guide:eval:judge:cache:{md5}` | String | 7d | judge 结果缓存（同输入免重复调用） |

---

## 四、链路采集契约（Span 数据规范）

> 对应原则 1/3：评测结构镜像链路结构，判据视图裁剪的证据来源。

### 4.1 Stage → businessData 契约

| Span 名 | businessData 必填字段 | 供什么评测用 |
|---------|----------------------|--------------|
| `L1` | `sensitiveHit`(bool), `faqHit`(bool), `faqId` | A 类直答率、FAQ 覆盖、敏感拦截正确性 |
| `L2` | `intent`, `intentConfidence`, `grade`, `rewriteRaw`, `rewriteFinal`, `slotsJson` | 意图准确率、改写质量（judge："改写是否丢失/偏离原意"）、分级分布 |
| `L3` | `query`, `candidates: [{sourceId, score, rank}]`, `candidateCount`, `costMsByChannel`(预留) | **recall@K / MRR**（核验前） |
| `L3.5` | `verifyIds`, `aliveIds`, `excluded: [{sourceId, reason}]`, `aliveCount`, `supplementRounds` | **误杀率**、剔除正确率（judge 抽检 reason 是否成立） |
| `L3-rerank` | `orderBefore: [sourceId]`, `orderAfter: [sourceId]` | 重排增益 ΔMRR |
| `L4`（generation-create） | `model`, `promptVersion`, `answerGround`, `usage{prompt/completion tokens}`, `replyType` | faithfulness（判官的 grounding 输入）、成本、prompt 版本对比 |
| `GOVERN` | `governorRetryUsed`, `intercepted`(bool), `interceptReason` | 输出治理拦截率与抽检正确率 |
| trace 级 metadata | `grade`, `intent`, `degradeLevel`, `costMs`, `storeCode`, `userId`, `source`(app/eval), `sessionId`, `stages` 汇总 | 系统健康度看板、采样过滤、run 关联 |

规范：
- 所有列表字段**截断上限 50 条**，防止大 payload（对齐 DoorDash transcript builder 的"trim oversized payloads"）。
- 所有判据在 judge 侧声明依赖切片（如 faithfulness 依赖 `L4.answerGround + reply`），judge 只喂切片——不把整棵 trace 丢给判官。

### 4.2 StageTracer / StageCostVO 扩展

```java
// StageCostVO 新增
private Map<String, Object> bizData;

// StageTracer 新增重载（向后兼容，原签名保留）
public <T> T trace(String stage, long budgetMs, Map<String, Object> bizData, Supplier<T> supplier) {
    long begin = System.currentTimeMillis();
    try {
        return supplier.get();
    } finally {
        long cost = System.currentTimeMillis() - begin;
        StageCostVO vo = new StageCostVO(stage, cost, budgetMs);
        vo.setBizData(bizData);
        stages.add(vo);
        log.info("TRACE_STAGE stage={} costMs={} ...", stage, cost);
    }
}
```

ChatBiz 调用侧改造（示意，L3 检索）：

```java
Map<String, Object> biz = new LinkedHashMap<>();
biz.put("query", ctx.getRewrittenQuery());
List<Candidate> candidates = tracer.trace(StageConstants.L3_RETRIEVE, l3BudgetMs, biz, () ->
        retrievalService.retrieve(query));
biz.put("candidates", toRankedList(candidates));   // [{sourceId, score, rank}]，截断 50
```

注意：`bizData` 在 supplier 返回后填充结果字段（执行前放输入，执行后放输出），`LangfuseTraceReporter` 上报时机在链路完成后（现状 `ChatBiz.java:166-186`），时序天然安全。

### 4.3 LLM 调用升级为 generation-create

`GenerateBiz` 中每次 LLM 调用（生成/改写/判官等）额外产出一条 `generation-create` 事件（复用现有 ingestion 批量通道）：

```jsonc
{
  "type": "generation-create",
  "body": {
    "traceId": "<messageId>",
    "parentObservationId": "<L4 spanId>",
    "name": "generate-reply",
    "model": "qwen3-32b",
    "input": "<promptVersionId + 变量摘要>",      // 全文太大则截断
    "output": "<reply>",
    "usage": { "promptTokens": 0, "completionTokens": 0 },
    "metadata": { "promptVersion": "v5", "temperature": 0.3 }
  }
}
```

Langfuse 据此自动聚合 token 成本、按模型/版本分布——prompt 实验的成本对比依赖此项。

### 4.4 Score 挂载规范

```
POST /api/public/scores
{
  "traceId": "<messageId>",
  "observationId": "<spanId 可选：阶段指标挂 span>",
  "name": "recall_at_5",            // 命名规范：<层>_<指标>，见 §5.1
  "value": 1,
  "dataType": "BOOLEAN",            // BOOLEAN | NUMBER | CATEGORICAL
  "comment": "golden=100234 rank=2 (pre-verify)",
  "datasetRunId": "<可选：run 内评分>",
  "metadata": { "runName": "rerank-bge-v2" }
}
```

---

## 五、指标体系与 LLM-as-Judge

### 5.1 四层指标体系

**第一层：规则断言（代码 evaluator，逐条全跑）**

| Score name | 挂载点 | 判定 | 对应现状 |
|------------|--------|------|----------|
| `intent_hit` | trace | intentCode 精确匹配 expectedIntent | 保留 |
| `recall_at_k`（核验前） | L3 span | golden sourceId ∈ 候选 top-K，value=1/K 补充记录 rank | **新增**（需 L3 bizData） |
| `recall_post_verify` | trace | 候选到达 **或** excludedIds（保留现有宽口径） | 迁移 |
| `verify_kill_rate` | L3.5 span | golden sourceId 出现在 excluded = **误杀，记 0** | **新增**：把现状"剔除也算命中"掩盖的误杀单独暴露 |
| `l0_rate` | trace | degradeLevel == L0 | 保留 |
| `stage_latency_ms` / `cost` | 各 span / generation | p50/p95、token 成本 | 部分已有 |

**第二层：LLM-as-Judge（语义判定，见 §5.2）**

| Score name | 判据类型 | 输入切片 |
|------------|----------|----------|
| `faithfulness` | guardrail 全局 | question + L4.answerGround + reply |
| `answer_relevance` | guardrail 全局 | question + reply |
| `compliance` | guardrail 全局 | reply + forbiddenTopics + disclaimer 要求 |
| `no_reasoning_leak` | guardrail 全局 | reply（模型腔/工具名泄漏检测，对标 DoorDash reasoning leakage 判据） |
| `points_coverage` | capability（e2e 用例专属，带 eligibility） | question + expectedOutput + reply |
| `rewrite_quality` | capability（多轮用例专属） | L2.rewriteRaw + rewriteFinal + 最近 3 轮 queries |

**第三层：人工 + 用户反馈**

| 信号 | 用途 |
|------|------|
| `user_feedback` score（差评=0/赞=1，来自 ews_ai_feedback） | 唯一不掺假的 ground truth；差评自动触发 judge 复核 + 入 Annotation Queue |
| 每周人工盲评 50 条 | 监控 judge 漂移；rubric 修订的输入 |
| 校准集标注 | judge 上线/改版前置条件（§7.3） |

**第四层：系统健康度（非用例评测，生产监控）**

Langfuse dashboard 按 intent/store/degradeLevel/promptVersion 切维度看：L0 率、各 stage p95、generation 成本、差评率、judge 判差率。**测试集得分与线上得分的 gap 即评测集覆盖缺口的信号**（Langfuse 官方实践）。

### 5.2 LLM-as-Judge 设计

**Rubric 结构（对齐 DoorDash：二值判据 + eligibility + 理由）**：

```
输入：criterion + evidence 切片（§5.1 表）
输出（JSON）：
{
  "applicable": true,        // eligibility：判据是否适用本用例（如 points_coverage 只适用于带 expectedOutput 的用例）
  "pass": false,
  "reason": "回答声称'原价399元'，但 facts 中无价格字段，属于无依据断言"
}
```

判据清单初始版（先 6 条，避免 Airbnb 告诫的"没看过失败就写 evaluator"）——**T3 启动前先人工读 50~100 条线上差评 trace 归纳失败模式再定稿**。

**判官模型选型**：比被测模型强一档且不同源（被测 Qwen 系 → 判官选非 Qwen 系 API 模型）[具体型号待评审]；判官调用异步、限速、带结果缓存（§3.4 Redis key）。

**校准流程（judge 上线的硬门槛，§7.3 详述）**：人工标 100 条 → 每判据算 precision/recall/F1 → **≥ 0.85 才可采信**，未达标则修订 rubric 锚点/补 few-shot 重校。rubric 任何修订后重新校准。

**成本控制**：回归跑批 = 全量；线上 = 差评 trace 100% + 降级 trace 100% + 每日随机抽样 N 条（默认 100，可配）。

### 5.3 回归门禁标准

| 门禁项 | 阈值（建议值，待评审） | 不放行动作 |
|--------|----------------------|-----------|
| `intent_hit` | 各 category ≥ 基线 - 1pp，且绝对值 ≥ 95% | 阻断发布 |
| `recall_at_5` | ≥ 基线 - 2pp，绝对值 ≥ 90% | 阻断发布 |
| `verify_kill_rate` | ≤ 2% 且不高于基线 | 阻断发布 |
| `faithfulness` pass | ≥ 基线 - 2pp，绝对值 ≥ 90% | 阻断发布 |
| `l0_rate` | 不低于基线 | 告警人工确认 |
| stage p95 | L3 ≤ 280ms / L3.5 ≤ 300ms / L4 ≤ 900ms（预算值） | 告警 |

门禁生效前提：样本量说明。1pp 的差异在小样本（<200 条）内无统计意义，门禁阈值需按各 dataset 实际规模校准；小 dataset 上采用"绝对阈值 + 人工复核 diff 明细"双保险。

---

## 六、API 接口设计

### 6.1 接口变更总表

| 接口 | 变更 | 说明 |
|------|------|------|
| `POST /eval/run` | **重构** | 新增 `datasetName`、`runName` 参数；数据源改 Langfuse Dataset；回写 Score；本地快照兜底 |
| `POST /eval/regression` | **新增** | 对指定 run 与 baseline run 做指标 diff，输出门禁结论 |
| `POST /eval/collect` | **修复** | 策略参数语义改 OR 并集；`negative=true` 真实生效；自动排除 `source=eval` 流量 |
| `POST /eval/collect/candidate/adopt` | **修改** | 双写：Langfuse Dataset item + 本地状态 |
| `GET /eval/report` | **保留兼容** | 本地快照口径不变；新增 `GET /eval/run/compare` 走 Langfuse 聚合 |
| `POST /feedback/report` | **新增** | 企微侧边栏差评上报 |
| `/eval/case/*` 管理接口 | **冻结** | 评测集主数据迁 Langfuse，接口保留只读兼容 |

### 6.2 POST /eval/run 详细设计

```
POST /eval/run?datasetName=guide-retrieval-golden&runName=rerank-bge-v2&limit=0
```

| 参数 | 必填 | 说明 |
|------|------|------|
| datasetName | 否 | 缺省跑全部 4 个 dataset；指定则单跑 |
| runName | 是 | 实验标识（如 `rerank-bge-v2`、`prompt-v6`），Run 对比的 key |
| limit | 否 | 0=全量；冒烟用 |

响应：`{ runId, datasets: [{name, total, summary}], gateReady: true }`

**执行流程（对应 §7.1 编号链）**：

1. 读 `ews_ai_eval_case`（enabled=1，is_deleted=0）作为用例数据源——**不依赖 Langfuse API 拉取**（主从反转后 runner 关键路径只碰业务库）；`langfuse_item_id` 为空的行先触发 DatasetSync 补同步
2. 逐条构建 `ChatRequest`：**sessionId = "eval-{runId}-{caseNo}"（每用例独立会话，修 P2）**；`source = "eval"`（修自污染）；`mentionedSkuIds` 从 metadata 注入（沿用现状 ≤10 条逻辑）
3. 走 ChatBiz 真实链路；trace 自动上报 Langfuse（`metadata: {datasetItemId, runName, runId, source:"eval"}`）
4. 规则断言（§5.1 第一层）→ `LangfuseClient.createScore(...)` 逐条回写（trace/span 级）
5. `JudgeService.evaluate(...)` 语义判据 → score 回写（判据名即 score name）
6. `LangfuseClient.createDatasetRunItem(datasetRunId, datasetItemId, traceId)` 关联（datasetItemId 取用例行的 `langfuse_item_id`，缺失则跳过关联并记数）
7. `ews_ai_eval_result` 落审计快照（含 dataset_run_id 列）——Langfuse Score 回写失败仅重试 1 次后丢弃并计数，评测本身不受影响（§7.4）

### 6.3 POST /eval/regression 详细设计

```
POST /eval/regression?runName=rerank-bge-v2&baseline=prod-20261025
```

1. 从 Langfuse 聚合两 run 的各 score name 分布（按 dataset × category 两级）
2. 与 §5.3 门禁表逐项比对
3. 响应：

```jsonc
{
  "verdict": "BLOCK",           // PASS | BLOCK | WARN
  "comparisons": [
    { "dataset": "guide-retrieval-golden", "metric": "recall_at_5",
      "baseline": 0.94, "candidate": 0.91, "delta": -3.0, "threshold": "-2pp",
      "pass": false },
    { "dataset": "guide-e2e-golden", "metric": "faithfulness",
      "baseline": 0.93, "candidate": 0.92, "delta": -1.0, "threshold": "-2pp", "pass": true }
  ],
  "regressedCases": ["item-42: golden=100234 未进候选 (rank=null)"]   // 回归明细样例，辅助归因
}
```

4. `EvalGateService` 将结论写 `guide:eval:gate:baseline`（若 PASS 可 `promote=true` 将 candidate run 设为新 baseline）

---

## 七、核心流程

### 7.1 离线回归评测流程

```
 1. 开发者改 prompt / 召回参数 / 模型
 2. POST /eval/run?runName=<实验名>
 3. EvalRunnerService 拉 Dataset items（Langfuse API，30min 缓存）
 4. for each item:
      4.1 ChatRequest{sessionId=eval-{run}-{item}, source=eval}
      4.2 ChatBiz 真实链路 → ChatResponse
      4.3 trace+spans+generations 自动上报 Langfuse（metadata 带 datasetItemId/runName）
      4.4 规则断言 → Scores 回写（trace/span 级）
      4.5 JudgeService 二值判据 → Scores 回写
      4.6 dataset-run-item 关联 + 本地快照
 5. POST /eval/regression?runName=<实验名>&baseline=<基线>
 6. EvalGateService 输出 PASS/BLOCK/WARN + 回归明细
 7. PASS → 发布；BLOCK → 按 regressedCases 归因（failures 已按判据天然聚类，对标 DoorDash）
```

### 7.2 线上采集-采纳闭环

```
 1. 线上问答 → MQ 落 ews_ai_trace_log + Langfuse（双通路，现状保留）
 2. 差评：用户侧边栏 POST /feedback/report → ews_ai_feedback
 3. EvalCollectorService（每日 3:30 + 手动）：
      3.1 SQL 过滤改为 OR 并集（修 P1）：
          WHERE source <> 'eval'
            AND ( degrade_level <> 'L0'
               OR latency_ms >= {slow-threshold}
               OR turn_count >= {multi-turn-min}
               OR trace_id IN (SELECT trace_id FROM ews_ai_feedback WHERE rating=1 AND create_time >= {window}) )
      3.2 策略归因在内存逐条判（DEGRADED/SLOW/MULTI_TURN/NEGATIVE_FEEDBACK），
          均不命中再按 random-n% 走 RANDOM —— 并集语义，RANDOM 恢复代表性
      3.3 trace_id 去重 → ews_ai_eval_candidate（PENDING）
 4. 人工在 Annotation Queue（或 /eval/collect/candidates 列表）审核：
      采纳 → adopt：Langfuse Dataset item（source=trace:xxx）+ 候选置 ADOPTED
      差评 trace：judge 自动复核（judge_score）辅助人工决策
 5. guide-online-mined dataset 滚动增长 → 纳入下一次回归
```

### 7.3 Judge 校准流程（新判据/judge 改版时执行）

```
 1. 从线上差评+回归失败 trace 中抽 100 条（覆盖各 category）
 2. 人工按 rubric 逐判据标注 pass/fail（ground truth）
 3. JudgeService 对同批跑判官 → 按判据算 precision/recall/F1
 4. F1 < 0.85 的判据：分析 mismatch reason → 修订锚点/few-shot → 回到 3
 5. 达标判据写 guide:eval:judge:calib:{criterion}（含样本量与日期）
 6. 未达标判据不上线打分（只记录不进门禁），标 REMOTE
 7. 每周人工盲评 50 条复核漂移；rubric 修订 → 重新校准
```

### 7.4 异常处理与降级

| 故障 | 行为 |
|------|------|
| Langfuse 不可用（评测期） | **评测完全不受影响**：用例读业务库、链路照跑、`ews_ai_eval_result` 照常落库（审计口径完整）；仅 Score/Run 关联失败——重试 1 次后丢弃并计数，恢复后用补录脚本按 batchId 重放（trace metadata 已含 runName，可重放关联） |
| Langfuse 不可用（采集期） | 采样器照常走本地 trace 表（本来就不依赖 Langfuse，P5 的死代码删除后无影响）；adopt 只写业务库，同步器恢复后自动补投影 |
| DatasetSync 失败 | 记数告警不阻塞评测；对账命令以 DB 为准输出待同步清单，恢复后补推 |
| 判官模型超时/失败 | 该条该判据不记分（不记 0 也不记 1，避免污染通过率）；失败率 > 20% 时跑批响应告警 |
| judge 与规则冲突 | 各自独立记分不合并；Annotation Queue 人工仲裁样例回流 rubric |

### 7.5 全链路时序图（Mermaid，配图查看需支持 Mermaid 的渲染器）

#### 7.5.1 离线评测执行全链路（POST /eval/run）

> 一轮评测的完整时序：从请求进入，到逐条用例跑真实链路、观测双通路上报、断言、本地快照、Langfuse Score 回写，最终聚合返回。

```mermaid
sequenceDiagram
    autonumber
    actor D as 开发者/CI流水线
    participant EC as EvalController
    participant ER as EvalRunnerService
    participant DB as ews_ai_eval_case<br/>(业务库主数据)
    participant LFC as LangfuseClient
    participant CB as ChatBiz<br/>(L1→L4 真实链路)
    participant REP as LangfuseTraceReporter
    participant LF as Langfuse
    participant MQ as RocketMQ→trace_log
    participant RES as ews_ai_eval_result

    D->>EC: POST /eval/run?runName=X&limit=0
    EC->>ER: run(limit, runName)
    ER->>LFC: createDatasetRun(X, desc)
    alt 当前版本无 runs API(404)
        LFC--xER: datasetRunId=null(仅告警,评测继续)
    else 版本支持
        LFC-->>ER: datasetRunId
    end
    ER->>DB: SELECT enabled=1 AND is_deleted=0
    DB-->>ER: 用例列表(含 langfuse_item_id/expected_*)
    loop 逐条用例(串行)
        ER->>ER: buildRequest(): 独立sessionId<br/>source=eval / mentionedSkuIds注入
        ER->>CB: chat(evalRequest)
        Note over CB: L1 限流/敏感词/FAQ → L2 改写/意图/分级<br/>→ L3 检索 → L3.5 核验/补检索/重排<br/>→ L4 生成+治理（全阶段 StageTracer 埋点见 7.6.2）
        CB-->>ER: ChatResponse(reply/intent/facts/excludedIds)
        par 观测双通路(异步)
            CB->>MQ: recordAsync(trace日志,失败降级直写)
            MQ->>MQ: 消费落 ews_ai_trace_log
        and
            CB->>REP: reportTrace(messageId,spans带bizData)
            REP->>LF: POST /ingestion(trace-create+span-create×N)
        end
        ER->>ER: 规则断言 intent/recall/keyword/L0
        ER->>RES: INSERT 结果行(含 dataset_run_id)
        ER->>LFC: createScore ×5(intent/recall/keyword/l0_hit=BOOLEAN, cost_ms=NUMERIC)
        ER->>LFC: createDatasetRunItem(runId,itemId,traceId)
        Note over ER,LFC: itemId 缺失时先调 DatasetSyncService.syncOne 现算<br/>投影失败仅计数，不阻塞评测(软依赖)
    end
    ER->>ER: 聚合 Report(意图/检索/关键词/L0率/耗时+投影计数)
    ER-->>D: {batchId, total, summary}
```

#### 7.5.2 评测集投影同步（POST /eval/sync，单向 DB→Langfuse）

> 主从契约的落地时序：业务库为唯一编辑入口；本版 Langfuse（v4.42）dataset-item 单体端点仅支持 DELETE，故已存在条目采用"删除重建"。

```mermaid
sequenceDiagram
    autonumber
    actor D as 调用方(手动/每日3:50定时)
    participant DS as DatasetSyncService
    participant DB as ews_ai_eval_case
    participant LFC as LangfuseClient
    participant LF as Langfuse

    D->>DS: POST /eval/sync
    DS->>LFC: ensureDataset ×4(intent/retrieval/e2e/online)
    alt dataset 已存在
        Note over LFC,LF: POST 返回 409 忽略 → GET 取 datasetId
    end
    DS->>DB: SELECT enabled=1 AND is_deleted=0
    DB-->>DS: 用例列表(217条)
    loop 每条用例
        DS->>DS: 构造 input(content/storeCode/mentionedSkuIds)<br/>metadata.sid=case_no(幂等键)
        DS->>LFC: upsertDatasetItem(dataset,sid,...)
        LFC->>LF: GET /dataset-items 分页拉全量
        Note over LFC: 该版 datasetId 过滤参数不生效<br/>→ 按 datasetName 客户端过滤
        alt sid 已存在(投影漂移)
            LFC->>LF: DELETE /dataset-items/{id}
            LFC->>LF: POST /dataset-items(重建)
        else 新用例
            LFC->>LF: POST /dataset-items
        end
        LFC-->>DS: datasetItemId
        DS->>DB: UPDATE langfuse_item_id + langfuse_synced_at
    end
    DS-->>D: {total, synced, failed, langfuseAvailable}
    Note over DS,DB: 任何一条失败仅计数告警，不阻塞其余用例
```

#### 7.5.3 线上采集 → 人工审核 → 采纳闭环

> 从线上真实问答到成为评测用例的完整生命周期。关键质量门槛：**转正永远是人的决定**（防止把错误答案固化进评测集）。

```mermaid
sequenceDiagram
    autonumber
    actor U as 线上用户(企微)
    participant CB as ChatBiz
    participant MQ as RocketMQ
    participant TL as ews_ai_trace_log
    participant FB as FeedbackBiz
    participant COL as EvalCollectorService<br/>(每日3:30/手动触发)
    participant CAND as ews_ai_eval_candidate
    actor H as 人工审核
    participant DS as DatasetSyncService
    participant CASE as ews_ai_eval_case

    U->>CB: 问答
    CB->>MQ: recordAsync(trace)
    MQ->>TL: 消费落库(MQ失败降级直写,双保险)
    opt 用户差评(最高优先级信号)
        U->>FB: POST /feedback/report(traceId,rating=1)
        FB->>FB: 落 ews_ai_feedback(trace_id 幂等,重复上报覆盖)
    end
    COL->>TL: OR并集查询(source≠eval 且 session非eval-*)<br/>差评 ∪ 降级 ∪ 慢查询 ∪ 多轮
    COL->>COL: 均未命中 → random-n% 随机兜底
    COL->>CAND: INSERT PENDING(trace_id去重, sample_reason归因)
    H->>CAND: GET /eval/collect/candidates(审核列表)
    alt 采纳(人工决定)
        H->>COL: POST /eval/collect/candidate/adopt
        COL->>CASE: INSERT(category=online, source=trace:xxx 溯源)
        COL->>CAND: PENDING→ADOPTED(eval_case_id 回填)
        COL->>DS: syncOne() 即时投影(失败由每日兜底补)
        DS->>DS: Langfuse dataset item 创建
    else 拒绝
        H->>COL: POST /eval/collect/candidate/reject
        COL->>CAND: PENDING→REJECTED
    end
    Note over CASE: 新用例自动纳入下一轮 /eval/run 回归
```

#### 7.5.4 回归门禁（POST /eval/regression）

```mermaid
sequenceDiagram
    autonumber
    actor D as 开发者/CI流水线
    participant EC as EvalController
    participant EG as EvalGateService
    participant RES as ews_ai_eval_result
    participant CASE as ews_ai_eval_case

    D->>EC: POST /eval/regression?candidate=A&baseline=B
    EC->>EG: regression(A, B)
    EG->>RES: 查两批次结果行
    EG->>CASE: join 取用例 category
    EG->>EG: category × 指标聚合(intent/recall 百分比)
    EG->>EG: 门禁判定(见 7.6.2 决策流程)
    alt 任一判据不过
        EG-->>D: verdict=BLOCK + regressedCases(≤20条明细)
    else 全部通过
        EG-->>D: verdict=PASS
    end
```

#### 7.5.5 被测链路内部时序（ChatBiz L1→L4，评测的驱动对象）

> 评测每条用例时，被测服务的内部执行顺序与各阶段的**证据埋点**（businessData，评测归因与 Langfuse span 的数据源）。

```mermaid
sequenceDiagram
    autonumber
    participant ER as EvalRunner/线上调用方
    participant CB as ChatBiz
    participant ST as StageTracer(bizData埋点)

    ER->>CB: chat(request)(source=eval,独立会话)
    CB->>ST: L1 限流→敏感词→FAQ匹配
    ST-->>ST: bizData{sensitiveHit, faqHit, faqId}
    CB->>ST: L2 改写(LLM/规则)→槽位→意图→分级
    ST-->>ST: bizData{rewriteRaw→rewriteFinal, intent, intentScore, grade, slotsJson}
    alt FAQ命中(A类直答,零LLM零检索)
        CB->>CB: FAQ答案直出(意图取FAQ的intentCode)
    else B类(检索不核验)
        CB->>ST: L3 检索(ES单路/RRF双路)
        ST-->>ST: bizData{query, candidates[sourceId,score,rank], channelDegraded}
        CB->>ST: L4 生成(候选语境注入,价格/库存禁提)
        ST-->>ST: bizData{replyType, degradeLevel, factsCount}
    else C类(动态事实,必核验)
        CB->>ST: L3.5 核验回源(候选+点名SKU+上轮复述)
        ST-->>ST: bizData{verifyIds, excluded[sourceId,reason], aliveCount}
        alt 存活=0
            CB->>CB: 核验熔断→转交接(禁止自由发挥)
        else 存活<topN
            CB->>CB: 补检索(≤2轮, deadline剩余≥400ms)
        end
        CB->>ST: L3-RERANK 业务重排
        ST-->>ST: bizData{orderBefore, orderAfter}
        CB->>ST: L4 生成+输出治理(facts注入+免责声明)
        ST-->>ST: bizData{replyType, degradeLevel, factsCount, answerGroundLen}
    end
    CB-->>ER: ChatResponse + stages[](供断言与观测上报)
```

### 7.6 交互与数据流总图

#### 7.6.1 用例来源四通道（数据流总图）

```mermaid
flowchart LR
    subgraph MAN["人工来源(冷启动主力)"]
        A1["手写意图模板<br/>gen_eval_cases.py<br/>12类×3~8条"]
        A2["人工种子集<br/>dataset-seeds/*.jsonl<br/>157条(含边界探针)"]
    end
    subgraph GEN["机器构造(需人工过审)"]
        B1["LLM口语变体<br/>gen_eval_cases.py --llm"]
        B2["真实商品构造<br/>--from-db 抽ads表<br/>golden=ITEM_IDNT"]
    end
    subgraph ONLINE["线上回流(增长主力)"]
        C1["线上问答<br/>ews_ai_trace_log"] --> C2["五路采样<br/>差评/降级/慢/多轮/随机"]
        C2 --> C3["候选池 PENDING"]
        C3 -->|"人工 adopt"| C4["转正"]
        C3 -->|"人工 reject"| C5["丢弃"]
    end
    A1 --> DB[("ews_ai_eval_case<br/>业务库主数据<br/>唯一编辑入口")]
    A2 --> DB
    B1 --> DB
    B2 --> DB
    C4 --> DB
    DB -->|"DatasetSync 单向投影<br/>sid=case_no 删除重建"| LF[("Langfuse Datasets<br/>UI只读")]
    DB -->|"/eval/run 读取(不依赖Langfuse)"| RUN["EvalRunner 跑批"]
    RUN -->|"Score×5 + run-item"| LF
    RUN --> OUT["回归门禁 verdict"]
```

#### 7.6.2 门禁判定决策流程

```mermaid
flowchart TD
    S["收集 candidate/baseline 两批结果<br/>category×指标聚合"] --> G1{"意图命中率 ≥ 95%<br/>(绝对线,全类目)"}
    G1 -->|"否"| BLOCK["BLOCK<br/>附 regressedCases 明细"]
    G1 -->|"是"| G2{"检索命中 ≥ 90%<br/>(retrieval/e2e 类目)"}
    G2 -->|"否"| BLOCK
    G2 -->|"是"| G3{"任一指标相对基线<br/>回退 > 2pp?"}
    G3 -->|"是"| BLOCK
    G3 -->|"否"| PASS["PASS<br/>(候选批次可设为新基线)"]
    BLOCK --> HUM["人工复核失败明细<br/>→ 按判据聚类归因"]
```

#### 7.6.3 Judge 校准流程（T3 规划态）

```mermaid
flowchart TD
    A["人工精读 50~100 条<br/>失败/差评 trace"] --> B["定稿 rubric 二值判据<br/>(含 eligibility 适用性判定)"]
    B --> C["人工标注 100 条<br/>逐判据 pass/fail"]
    C --> D["判官模型跑同批"]
    D --> E{"按判据计算<br/>Precision/Recall/F1"}
    E -->|"F1 < 0.85"| F["分析 mismatch reason<br/>修订评分锚点/few-shot"]
    F --> D
    E -->|"F1 ≥ 0.85"| G["校准报告入库<br/>(guide:eval:judge:calib:*)<br/>judge 采信,指标进门禁"]
    G --> H["每周人工盲评50条<br/>监控漂移;rubric修订→重新校准"]
    F -.->|"未达标判据"| X["只记录不进门禁<br/>标记 REMOTE"]
```

#### 7.6.4 指标回写与证据挂载关系

```mermaid
flowchart LR
    subgraph TRACE["单条评测 trace(Langfuse)"]
        T["trace-create<br/>metadata: grade/intent/degradeLevel/source"]
        S1["span L1<br/>sensitiveHit/faqHit"]
        S2["span L2<br/>rewrite前后对照/intent/grade"]
        S3["span L3<br/>candidates[rank,score]"]
        S4["span L3.5<br/>excluded[reason]"]
        S5["span L3-RERANK<br/>orderBefore/After"]
        S6["span L4<br/>replyType/factsCount"]
    end
    T --> SC1["Score: intent_hit / l0_hit<br/>(trace级 BOOLEAN)"]
    S3 --> SC2["Score: recall_at_k<br/>(挂span,规划态)"]
    S4 --> SC3["Score: verify_kill_rate<br/>(挂span,规划态)"]
    RES(["本地 ews_ai_eval_result<br/>(审计快照+门禁数据源)"]) <-.->|"同源数据"| SC1
```

---

## 八、配置与部署

### 8.1 配置项（Apollo `ai-guide-server` 命名空间）

```yaml
langfuse:
  enabled: true
  url: https://langfuse.xxx.internal
  public-key: pk-...
  secret-key: sk-...

eval:
  collect:
    cron: "0 30 3 * * ?"
    random-n: 10                 # RANDOM 采样百分比（修复后恢复真实含义）
    slow-threshold-ms: 3000
    multi-turn-min: 3
    negative-window-days: 7      # 差评采集回溯窗口
  run:
    judge-enabled: true
    judge-sample-online: 100     # 线上每日 judge 条数
    dataset-cache-minutes: 30
judge:
  model: qwen-max                # 判官模型 [待评审]
  timeout-ms: 15000
  qps-limit: 5
  min-calib-f1: 0.85
gate:
  baseline-run: prod-20261025
  thresholds: ...                # §5.3 门禁表配置化
```

### 8.2 分期落地路线

| 阶段 | 内容 | 工作量 | 交付判据 |
|------|------|--------|----------|
| **T0 修数据源**（本方案底线） | P1 OR 采样、P2 独立 sessionId、`source` 标记防自污染、`ews_ai_feedback` 表 + 上报接口 + 差评采集、删除 LangfuseClient 死代码/改注释（P5） | 2~3 人日 | 采样分布合理；评测 trace 不再回流候选池；差评可查 |
| **T1 数据契约** | StageTracer/StageCostVO 扩展、ChatBiz 各 stage 填 businessData（§4.1 契约表）、generation-create | 3~4 人日 | Langfuse 上任一 trace 可看到带 rank 的候选列表与 excluded 理由 |
| **T2 评测集与执行改造** | DatasetSync 同步器（§3.5）、`ews_ai_eval_case` 加列（langfuse_item_id/sid/synced_at）、LangfuseClient 实现 Score/Run/RunItem API、EvalRunner 重构（§6.2：读 DB + 回写 Score + run 关联）、种子 JSONL 导入业务库（`--to-db`）、adopt 改为只写业务库、/eval/regression | 5~8 人日 | DB→Langfuse 投影一致；run 对比可用；runner 关键路径不依赖 Langfuse |
| **T3 质量层** | 人工读 100 条差评/失败 trace → 定稿 rubric 判据 → JudgeService + 校准（§7.3）→ 门禁接入发布流程 | 1.5~2 周（含人工标注） | 判据 F1 ≥ 0.85；门禁在发布流程生效 |
| **T4 多轮模拟**（对标 DoorDash Flywheel，按需启动） | 模拟用户 LLM + 外部数据 fixture（商品/库存快照录制回放）+ 多轮场景生成（从 MULTI_TURN 采集 trace 反推场景） | 2~3 周 | 50 场景 × 8 trial 自动跑通；多轮回归可离线复现 |

> T4 说明：现状 MULTI_TURN 采样只解决"发现"多轮问题，**评测本身全是单轮**——多轮上下文（改写、指代、上一轮复述）的正确性目前无覆盖，这是与 DoorDash 差距最大的一块，但依赖 T1/T3 的地基，不建议提前。

### 8.3 风险与对策

| 风险 | 对策 |
|------|------|
| 判官不可靠导致门禁误杀/漏放 | 硬校准门槛（F1<0.85 不进门禁）；每周盲评监控漂移；judge 自身误判率纳入门禁观测（对标 DoorDash"评测系统自己的 bug report"） |
| Langfuse 自建实例运维成本 | 评测关键路径（runner 读业务库）不依赖 Langfuse，故障只影响 Score/Run 关联与看板，可降级运行（§7.4） |
| 同步不一致/误在 Langfuse UI 编辑 | 治理规则：业务库为唯一编辑入口，Langfuse UI 对评测集只读（§3.2）；每日兜底对账任务以 DB 覆盖投影，漂移自动收敛 |
| 评测跑批打满线上依赖（LLM 配额/检索 QPS） | run 支持并发上限与限速配置；跑批窗口避开高峰；eval 流量独立限流桶 |
| 评测集污染（线上错答被采纳为标准答案） | adopt 必须人工确认；差评 trace 先过 judge 复核；`source=trace:` 溯源支持事后修复用例 |
| 迁移期新旧双轨混乱 | 主从已定：业务库为主、Langfuse 为投影；种子/采纳/编辑全部走业务库入口，直推 Langfuse 的脚本仅限本地联调；一个迭代周期后收回联调通道 |

---

## 参考链接

- DoorDash, *Building Ask DoorDash (Part 3): Evaluation*, 2026-06 — https://careersatdoordash.com/blog/building-ask-doordash-part-three-evaluation
- DoorDash, *A Simulation and Evaluation Flywheel to Develop LLM Chatbots*, 2026-01 — https://careersatdoordash.com/blog/doordash-simulation-evaluation-flywheel-to-develop-llm-chatbots-at-scale
- Airbnb 三层评测框架（programmatic / LLM judge / human）转述 — https://agentic-design.ai/ru/news-hub/do-evals-airbnb-way-0a348e
- Langfuse, *LLM Evaluation: Methods and Best Practices* — https://langfuse.com/blog/2025-11-12-evals
- Langfuse, *LLM-as-a-Judge* — https://langfuse.com/docs/evaluation/evaluation-methods/llm-as-a-judge
- Langfuse, *Dataset Experiments* — https://langfuse.com/docs/experiment/management
