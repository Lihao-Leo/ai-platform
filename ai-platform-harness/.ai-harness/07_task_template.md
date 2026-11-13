# AI 开发任务单

## 📋 基本信息
- **需求名称**：
- **需求日期**：
- **目标服务**：☐ ai-gateway　　☐ ai-knowledge-server
- **关联技术方案**：`ai-coding/output/{日期}_{需求名称}/1-技术文档/技术方案_{需求名称}.md` 或 飞书链接

## 🎯 本次需要实现的功能
1.
2.
3.

## 📦 需要新增/修改的文件

### knowledge-server
| 层 | 文件 | 新增/修改 |
|---|---|---|
| Controller | | ☐ 新增　☐ 修改 |
| Biz | | ☐ 新增　☐ 修改　☐ 不涉及 |
| Service | | ☐ 新增　☐ 修改 |
| DTO / Request / Response | | ☐ 新增　☐ 修改 |
| DO | | ☐ 新增　☐ 修改　☐ 不涉及 |
| Mapper + XML | | ☐ 新增　☐ 修改　☐ 不涉及 |
| integration | | ☐ 新增　☐ 修改　☐ 不涉及 |

### ai-gateway
| 类型 | 文件 | 新增/修改 |
|---|---|---|
| Filter | | ☐ 新增　☐ 修改　☐ 不涉及 |
| Config | | ☐ 新增　☐ 修改　☐ 不涉及 |
| Error | | ☐ 新增　☐ 修改　☐ 不涉及 |

### 数据库
- [ ] 新增 DDL
- [ ] 修改表结构
- [ ] 不涉及

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 数据库规范 → `.ai-harness/04_tech_std.md`
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）

### 接口与参数
- [ ] 入参校验（@Valid + @NotBlank/@NotNull）
- [ ] 统一返回体（Result.success / Result.fail）
- [ ] 分页用 BasePageRequest + IPage
- [ ] 无 PUT/DELETE 方法（用 POST 替代）

### 异常与日志
- [ ] 异常处理（BusinessException，不暴露堆栈）
- [ ] 日志输出（@Slf4j 占位符，不拼接字符串）
- [ ] 无空 catch 块
- [ ] 敏感信息不暴露（不记录密码/Token/API Key）

### 数据与缓存
- [ ] SQL 安全（`#{}` 禁止 `${}`）
- [ ] 软删除过滤（XML 含 `is_deleted = 0`）
- [ ] 缓存 Key 有 TTL
- [ ] 事务内无缓存操作

### 架构与规范
- [ ] 不跨层调用（DO 不出 dal 层）
- [ ] 无循环内 DB/Redis/HTTP 调用（N+1）
- [ ] 外部 HTTP 调用有超时和重试
- [ ] 依赖注入用 @Resource（非 @Autowired）
- [ ] 无魔法值（状态值用常量或枚举注释说明）
- [ ] Harness 代码未修改

### 项目名片
- [ ] 代码变更后检查是否需要更新 `.map/` 对应文件
