# AI-Coding 操作手册

> 本文档是 AI 辅助编码体系的完整使用指南，面向使用 Claude Code 进行日常开发的团队成员。

---

## 一、体系总览

AI-Coding 由三层架构组成：

```
┌─────────────────────────────────────────────────┐
│  CLAUDE.md（入口）                                │  ← Claude Code 会话启动时自动加载
│  每个项目根目录各一份，指向 harness + .map          │
├─────────────────────────────────────────────────┤
│  .ai-harness/（规范）                             │  ← 管所有项目"怎么写代码"
│  8 个文档：架构、代码规范、API规范、技术规范...       │
├─────────────────────────────────────────────────┤
│  .map/（项目名片）                                │  ← 管每个项目"长什么样"
│  L0-L3 四级地图：入口、领域、基础设施              │  每个服务项目独立一份
├─────────────────────────────────────────────────┤
│  ai-coding/（工具箱）                             │  ← 工作流引擎
│  prompts/ 提示词 + scripts/ 脚本 + output/ 归档   │
└─────────────────────────────────────────────────┘
```

### 各层职责

| 层 | 目录 | 职责 | 谁维护 |
|---|------|------|--------|
| 规范 | `.ai-harness/` | 跨项目通用的编码规则（命名、分层、SQL、缓存...） | 架构组 |
| 名片 | `.map/` | 单个项目的结构导航（入口、模型、调用链） | AI + 开发者 |
| 工具 | `ai-coding/` | 提示词、脚本、产出归档 | AI + 开发者 |
| 入口 | `CLAUDE.md` | 每个项目的入口指引，链接到上述三层 | AI 自动生成 |

### 目录结构

```
ai-platform-harness/                        ← 规范仓库（共享）
├── CLAUDE.md                               ← 总入口
├── .ai-harness/                            ← 8 个规范文档
│   ├── 01_arch_overview.md                     架构总览
│   ├── 02_code_std.md                          代码规范
│   ├── 03_api_std.md                           API 规范
│   ├── 04_tech_std.md                          技术规范（DB/Redis/MQ）
│   ├── 05_biz_limit.md                         异常/日志/同步任务
│   ├── 06_ai_constraint.md                     AI 约束 + 跨层依赖规则
│   ├── 07_task_template.md                     任务模板 + 验收清单
│   └── 08_workflow.md                          五阶段工作流
├── ai-coding/                              ← 工具箱
│   ├── prompts/                                12 个提示词
│   │   ├── 0-需求文档/                            需求生成、需求评审
│   │   ├── 1-技术文档/                            技术文档生成、技术方案评审
│   │   ├── 2-任务拆解/                            任务拆解
│   │   ├── 3-代码生成/                            代码生成
│   │   ├── 4-验证反馈/                            启动诊断/质量检查/业务测试/沉淀总结
│   │   ├── 5-项目名片/                            生成 .map/
│   │   └── 6-文档沉淀/                            文档沉淀
│   ├── scripts/                                2 个检查脚本
│   │   ├── check-harness.sh                      规范扫描（8 项检查）
│   │   └── check-entity-leak.sh                  DO 泄漏检测
│   └── output/                                 产出归档
│       └── {日期}_{需求名}/
│           ├── 0-需求文档/
│           ├── 1-技术文档/
│           ├── 2-任务拆解/
│           └── ...
│
ai-knowledge-server/                        ← 业务服务（各自独立）
├── CLAUDE.md                               ← 项目入口
├── .map/                                   ← 项目名片
│   ├── L0-OVERVIEW.md
│   ├── L1-ENTRY.md
│   ├── L2-DOMAIN-CONFIG.md
│   ├── L2-DOMAIN-SYNC.md
│   ├── L3-INFRASTRUCTURE.md
│   └── MAP_UPDATE_GUIDE.md
└── app/ ...
```

---

## 二、快速上手

### 2.1 环境要求

- Claude Code CLI 已安装并登录
- 项目已配置 `additionalWorkingDirectories` 指向 `ai-platform-harness`

```json
// 每个服务项目的 .claude/settings.json
{
  "additionalWorkingDirectories": ["../ai-platform-harness"]
}
```

### 2.2 会话启动

在任意服务项目目录下启动 Claude Code：

```bash
cd ~/ai_project/ai-knowledge-server
claude
```

Claude 会自动加载：
1. 该项目的 `CLAUDE.md` → 发现 harness 规范和 .map/ 地图
2. `ai-platform-harness/CLAUDE.md` → 获取完整工作流和工具索引

### 2.3 快捷触发词

| 你说的话 | Claude 做什么 |
|---------|-------------|
| **"按工作流走"** | 完整五阶段：需求澄清 → 技术方案 → 任务拆解 → 编码 → 验证+沉淀 |
| **"帮我做 XXX"** | 快速模式：跳过文档阶段，直接编码（仍遵循规范） |
| **"接入 harness"** | 新项目初始化：扫描项目 → 生成 .map/ → 配置 settings.json |
| **"检查代码"** | 运行规范扫描脚本 + 验收标准检查 |
| **"拆解任务"** | 根据技术方案拆解编码任务清单 |
| **"提交"** | 执行 git commit |

---

## 三、核心工作流：五阶段

```
需求澄清 → 技术方案 → 任务拆解 → 编码+自检 → 验证+沉淀
 ↑确认      ↑审批      ↑审批       ↑授权
```

每个阶段之间都有审批关卡，未经确认不会自动进入下一阶段。

### 阶段 0：需求澄清

**触发**：直接告诉 Claude 你要做什么

**流程**：
1. Claude 以产品经理角色，通过 3 轮选择题逐步澄清需求
2. 每轮 5-8 个选择题（可跳过已明确的轮次）
3. 信息充分后生成结构化需求文档

**产出**：
```
ai-coding/output/{日期}_{需求名}/0-需求文档/需求文档_{需求名}.md
```

**可选：需求评审** — 用 `需求校验评审` 提示词，从 3 个视角 6 个维度审查需求质量。

### 阶段 1：技术方案

**触发**：需求确认后，说"生成技术方案"或"按工作流走"

**Claude 会做什么**：
1. 读取 `.ai-harness/` 对应规范文档
2. 读取 `.map/L0-OVERVIEW.md` 了解项目现状
3. 读取相关现有代码
4. 生成包含 6 个章节的技术方案

**技术方案结构**：
```
一、项目概述（背景 + 目标）
二、系统架构（架构图 + 技术栈 + 目录结构）
三、API 接口设计（接口表 + 入参出参 + 错误码）
四、数据库设计（DDL + Redis Key）
五、核心流程（调用链 + 决策点 + 异常处理）
六、配置与部署（配置项 + DDL 执行顺序）
```

**产出**：
```
ai-coding/output/{日期}_{需求名}/1-技术文档/技术方案_{需求名}.md
```

**审批关卡** — 等待你确认，可修改方案后继续。

**可选：方案评审** — 用 `技术方案评审` 提示词，从 4 个维度审查方案。

### 阶段 2：任务拆解

**触发**：技术方案确认后，说 **"拆解任务"**

**拆解顺序**（自底向上）：
```
DDL → DO → Mapper + XML → Service 接口 + 实现 → Biz → Controller → Request/Response → 配置文件
```

**任务清单格式**：

| 字段 | 说明 |
|------|------|
| 关联技术方案 | 文件路径 |
| 任务编号 | T01, T02, T03... |
| 任务描述 | 做什么 |
| 涉及文件 | 完整路径 + 新增/修改 |
| 依赖任务 | 哪些任务必须先完成 |
| 验收标准 | 怎样算完成 |

**产出**：
```
ai-coding/output/{日期}_{需求名}/2-任务拆解/AI_TASK_{日期}_{模块}.md
```

**审批关卡** — 等待你确认，可增删任务、调整顺序。

### 阶段 3：编码 + 自检

**触发**：说 **"开始编码"**、**"执行任务"** 或 **"执行任务 T01-T03"**

**执行规则**：
1. 支持全部执行或指定范围（如 "执行 T01-T03"）
2. 每个任务开始前：读取技术方案 + `.ai-harness/` 规范 + 相关代码
3. 生成代码后自动运行 `check-harness.sh` 规范扫描
4. 每个任务完成后输出自检结果

**自检清单（18 项）**：

| 维度 | 检查项 |
|------|--------|
| 分层 | DO 不出 dal 层、Service 接口不暴露 DO、Controller 不直接调 Mapper |
| Harness | 未修改 Result/BusinessException 等基类 |
| 禁止项 | 无 @Autowired、PageHelper、`${}`、Nacos |
| SQL | `#{}` 参数化、is_deleted 过滤、索引合理 |
| 缓存 | TTL 合理、事务内无缓存操作 |
| 接口 | 入参 @Valid、日志占位符、HTTP 超时重试 |

**产出**：
```
ai-coding/output/{日期}_{需求名}/3-代码生成/代码生成报告_{日期}.md
```

### 阶段 4：验证

| 验证方式 | 提示词 | 说明 |
|---------|--------|------|
| 启动诊断 | 1-启动诊断修复 | 编译/启动失败时 5 步诊断修复 |
| 代码质量 | 2-代码质量检查 | 自动扫描 + 18 项验收标准检查 |
| 业务测试 | 3-业务测试验证 | 生成测试用例 + 执行 + 修复循环 |
| 沉淀总结 | 4-沉淀总结 | 提取可复用经验，更新 .ai-harness/ 或 .map/ |

---

## 四、自动化脚本

### 4.1 check-harness.sh — 规范扫描

```bash
# 用法
./ai-coding/scripts/check-harness.sh <项目源码根目录>

# 示例
./ai-coding/scripts/check-harness.sh ~/ai_project/ai-knowledge-server
```

**8 项检查**：

| # | 级别 | 检查项 | 说明 |
|---|------|--------|------|
| 1 | Critical | SQL 注入 | Mapper XML 中是否出现 `${}` |
| 2 | Critical | 跨层调用 | Controller 是否直接注入 Mapper |
| 3 | Critical | DO 暴露 | Controller 方法签名是否含 DO |
| 4 | Critical | 软删除 | XML 是否缺 `is_deleted = 0` |
| 5 | Warning | @Autowired | 是否用了 @Autowired（应用 @Resource） |
| 6 | Critical | System.out | 是否用了 System.out（应用 @Slf4j） |
| 7 | Critical | 空 catch 块 | 是否有空 catch 块 |
| 8 | Warning | RuntimeException | 是否用了 RuntimeException（应用 BusinessException） |

### 4.2 check-entity-leak.sh — DO 泄漏检测

```bash
# 用法
./ai-coding/scripts/check-entity-leak.sh <项目源码根目录>

# 示例
./ai-coding/scripts/check-entity-leak.sh ~/ai_project/ai-knowledge-server
```

检测 DO 类是否被 dal 层之外的代码引用。合法场景（Service Impl 内部使用）会被报告，需要人工判断。

---

## 五、项目名片（.map/）

### 5.1 什么是 .map/

.map/ 是项目的导航地图，记录"做什么"和"谁调用谁"，不记录"怎么实现"。AI 首次接触项目时通过 .map/ 快速理解项目结构。

### 5.2 四级地图

| 层级 | 文件 | 内容 | 何时读取 |
|------|------|------|---------|
| L0 | `L0-OVERVIEW.md` | 技术栈、服务信息、调用链概览 | 首次接触项目 |
| L1 | `L1-ENTRY.md` | Controller 总览、DTO 速查 | 开发/修改接口 |
| L2 | `L2-DOMAIN-*.md` | 领域模型、调用链、Mapper 速查 | 修改业务逻辑 |
| L3 | `L3-INFRASTRUCTURE.md` | 表结构、缓存、外部集成、调度任务 | 涉及 DB/Redis/外部调用 |

### 5.3 何时更新 .map/

代码变更后检查以下规则：

| 变更类型 | 需要更新的地图 |
|---------|-------------|
| 新增/修改 Controller 方法 | L1-ENTRY.md |
| 新增/修改 DTO/VO/枚举 | L1-ENTRY.md |
| 新增/修改 Service/Biz 方法 | L2-DOMAIN-*.md |
| 新增/修改 Mapper 方法 | L2-DOMAIN-*.md |
| 新增表/修改表结构 | L3-INFRASTRUCTURE.md |
| 新增缓存 Key | L3-INFRASTRUCTURE.md |
| 新增外部集成 | L3-INFRASTRUCTURE.md |

更新时在文件头部更新记录中追加日期和变更说明。

---

## 六、新服务接入

当有新服务加入平台时：

```bash
# 在新服务项目目录下启动 Claude Code
cd ~/ai_project/新服务
claude

# 对 Claude 说：
"扫描这个项目，接入 harness 规范体系"
```

Claude 会自动完成：
1. 扫描项目结构、技术栈、模块划分
2. 创建 `.claude/settings.json`（配置 additionalWorkingDirectories）
3. 生成 `.map/` 全部文件（L0-L3 + MAP_UPDATE_GUIDE）
4. 创建项目根目录 `CLAUDE.md`（入口指引）

---

## 七、常见场景操作指南

### 场景 1：新需求开发（标准流程）

```
你: 我需要给知识库配置加一个启用/禁用的批量操作功能
Claude: [3轮需求澄清选择题...]
你: [回答选择]
Claude: [生成需求文档] → 等待确认
你: 确认，生成技术方案
Claude: [生成6章节技术方案] → 等待确认
你: 确认，拆解任务
Claude: [生成任务清单 T01-T05] → 等待确认
你: 确认，开始编码
Claude: [逐任务编码 + 自检] → 等待确认
你: 检查代码
Claude: [运行脚本 + 质量检查]
你: 提交
Claude: [git commit]
```

### 场景 2：快速修 Bug

```
你: 帮我修一下同步记录查询报错的问题
Claude: [读取相关代码] → [定位问题] → [修复] → [自检]
```

不需要走完整工作流，但仍遵循编码规范。

### 场景 3：代码规范检查

```
你: 检查代码
Claude: [运行 check-harness.sh + check-entity-leak.sh]
        [18 项验收标准检查]
        [输出检查报告]
```

### 场景 4：已有技术方案，只做编码

```
你: 按 ai-coding/output/20260430_知识库同步/1-技术文档/技术方案_知识库同步.md 拆解任务
Claude: [读取方案] → [生成任务清单]
你: 确认，执行任务 T01-T03
Claude: [编码 + 自检]
```

---

## 八、产出归档

每个需求的全部阶段产出统一归档：

```
ai-coding/output/{日期}_{需求名}/
├── 0-需求文档/
│   └── 需求文档_{需求名}.md
├── 1-技术文档/
│   └── 技术方案_{需求名}.md
├── 2-任务拆解/
│   ├── AI_TASK_{日期}_模块A.md
│   └── AI_TASK_{日期}_模块B.md
├── 3-代码生成/
│   └── 代码生成报告_{日期}.md
└── 6-文档沉淀/
    └── 文档沉淀_{需求名}.md
```

---

## 九、注意事项

1. **不主动提交** — Claude 不会自动 git commit，需要你明确说"提交"
2. **不主动修改配置** — Apollo / Dify 配置只生成内容，由你手动操作
3. **不主动操作数据库** — DDL / 数据变更需你确认后执行
4. **不跳过审批** — 五阶段工作流每个阶段都需要你确认
5. **规范优先** — 不确定时先查阅 `.ai-harness/`，不臆造不存在的类或方法
