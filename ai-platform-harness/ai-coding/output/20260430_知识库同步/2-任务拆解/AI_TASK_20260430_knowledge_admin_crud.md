# AI 开发任务单

## 📋 基本信息
- **需求名称**：知识库同步 - 管理后台 CRUD 接口
- **需求日期**：2026-04-30
- **目标服务**：☐ ai-gateway　　☑ ai-knowledge-server
- **关联技术方案**：`docs/技术方案_知识库同步.md`

## 🎯 本次需要实现的功能
1. 知识库配置管理（KnowledgeConfigController）：
   - 新增配置（POST /config/create）
   - 修改配置（POST /config/update）
   - 删除配置（POST /config/delete）— 逻辑删除
   - 查询配置详情（GET /config/get?id=）
   - 分页查询配置列表（GET /config/page）
2. 同步记录查询（SyncRecordController）：
   - 手动触发同步（POST /sync-record/sync）
   - 分页查询同步记录（GET /sync-record/page）— 按 sync_date 倒序
   - 查询同步记录详情（GET /sync-record/get?id=）
3. 同步失败详情查询（SyncFailDetailController）：
   - 分页查询失败详情（GET /sync-fail/page）— 按 record_id 过滤
4. 配置缓存策略：配置变更时主动删除 Redis 缓存（`ai:knowledge:config:{configId}`，Cache Aside）

## 📦 需要新增/修改的文件

### knowledge-server
| 层 | 文件 | 新增/修改 |
|---|---|---|
| Controller | web/controller/KnowledgeConfigController.java | ☑ 新增　☐ 修改 |
| Controller | web/controller/SyncRecordController.java | ☑ 新增　☐ 修改 |
| Controller | web/controller/SyncFailDetailController.java | ☑ 新增　☐ 修改 |
| Biz | biz/KnowledgeConfigBiz.java | ☑ 新增　☐ 修改 |
| Biz | biz/SyncRecordBiz.java | ☑ 新增　☐ 修改 |
| Service | service/KnowledgeConfigService.java | ☑ 新增　☐ 修改 |
| Service | service/impl/KnowledgeConfigServiceImpl.java | ☑ 新增　☐ 修改 |
| Service | service/SyncRecordService.java | ☑ 新增　☐ 修改 |
| Service | service/impl/SyncRecordServiceImpl.java | ☑ 新增　☐ 修改 |
| Service | service/SyncFailDetailService.java | ☑ 新增　☐ 修改 |
| Service | service/impl/SyncFailDetailServiceImpl.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/vo/KnowledgeConfigVO.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/vo/SyncRecordVO.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/vo/SyncFailDetailVO.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/request/KnowledgeConfigCreateRequest.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/request/KnowledgeConfigUpdateRequest.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/request/KnowledgeConfigPageRequest.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/request/SyncRecordPageRequest.java | ☑ 新增　☐ 修改 |
| DTO / Request / Response | model/request/SyncFailDetailPageRequest.java | ☑ 新增　☐ 修改 |
| DO | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Mapper + XML | | ☐ 新增　☐ 修改　☑ 不涉及 |
| integration | | ☐ 新增　☐ 修改　☑ 不涉及 |

### ai-gateway
| 类型 | 文件 | 新增/修改 |
|---|---|---|
| Filter | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Config | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Error | | ☐ 新增　☐ 修改　☑ 不涉及 |

### 数据库
- [ ] 新增 DDL
- [ ] 修改表结构
- [☑] 不涉及

## 🔗 调用层级图

```
┌──────────────────────────────────────────────────────────────────────────┐
│                      KnowledgeConfigController                           │
│  POST /ai/knowledge/config/create   → configBiz.createConfig(req)       │
│  POST /ai/knowledge/config/update   → configBiz.updateConfig(req)       │
│  POST /ai/knowledge/config/delete   → configBiz.deleteConfig(id)        │
│  GET  /ai/knowledge/config/get       → configBiz.getConfig(id)          │
│  GET  /ai/knowledge/config/page      → configBiz.pageConfig(req)        │
└───────────────┬──────────────────────────────────────────────────────────┘
                │
                ▼
┌──────────────────────────────────────────────────────────────────────────┐
│                      KnowledgeConfigBiz (biz 层)                         │
│                                                                          │
│  createConfig(req):                                                      │
│    ├── req 参数校验（@Valid 已在 Controller 完成）                       │
│    ├── configService.create(req)  ─→ Service 层                         │
│    └── 返回 configId                                                     │
│                                                                          │
│  updateConfig(req):                                                      │
│    ├── configService.update(req) ─→ Service 层                          │
│    └── redis.delete("ai:knowledge:config:" + configId) ─→ Redis         │
│                                                                          │
│  deleteConfig(id):                                                       │
│    ├── configService.delete(id)  ─→ Service 层                          │
│    └── redis.delete("ai:knowledge:config:" + id) ─→ Redis               │
│                                                                          │
│  getConfig(id):                                                          │
│    ├── redis.get("ai:knowledge:config:" + id) ─→ Redis                  │
│    │     ├── 命中 → 直接返回                                             │
│    │     └── 未命中 → configService.getById(id) ─→ Service 层           │
│    │                → redis.set(key, json, 30min) ─→ Redis              │
│    └── 返回 VO                                                           │
│                                                                          │
│  pageConfig(req):                                                        │
│    └── configService.page(req)  ─→ Service 层 → Mapper                  │
└──────────────────────────────────────────────────────────────────────────┘
                │
                ▼
┌──────────────────────────────────────────────────────────────────────────┐
│  KnowledgeConfigServiceImpl (service 层)                                 │
│    │                                                                     │
│    ├── create(req):                                                      │
│    │     DO configDO = convert(req);  // Request → DO 转换              │
│    │     configMapper.insert(configDO);                                  │
│    │     return configDO.getId();                                        │
│    │                                                                     │
│    ├── update(req):                                                      │
│    │     DO configDO = convert(req);                                     │
│    │     configMapper.updateById(configDO);                              │
│    │                                                                     │
│    ├── delete(id):                                                       │
│    │     configMapper.deleteById(id);  // 逻辑删除 (@TableLogic)         │
│    │                                                                     │
│    ├── getById(id):                                                      │
│    │     DO configDO = configMapper.selectById(id);                      │
│    │     return convert(configDO);  // DO → VO 转换                     │
│    │                                                                     │
│    └── page(req):                                                        │
│          Page<DO> page = new Page<>(req.getPageNo(), req.getPageSize()); │
│          IPage<DO> result = configMapper.selectPageByCondition(page, req)│
│          return PageResponse.of(result, this::convert);                  │
└──────────────────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────────────────┐
│  SyncRecordController & SyncFailDetailController（结构同上）              │
│    │                                                                     │
│    │  GET /ai/knowledge/sync-record/page → syncRecordBiz.page(req)      │
│    │  GET /ai/knowledge/sync-record/get  → syncRecordBiz.getById(id)    │
│    │  GET /ai/knowledge/sync-fail/page   → syncFailBiz.page(req)        │
│    │                                                                     │
│    │  ⚠️ 只读接口，无 Redis 缓存，无写操作                               │
└──────────────────────────────────────────────────────────────────────────┘
```

## 📝 核心伪代码

### KnowledgeConfigController

```java
@RestController
@RequestMapping("/config")
@Slf4j
public class KnowledgeConfigController {

    @Resource
    private KnowledgeConfigBiz knowledgeConfigBiz;

    @PostMapping("/create")
    public Result<Long> createConfig(@RequestBody @Valid KnowledgeConfigCreateRequest request) {
        Long id = knowledgeConfigBiz.createConfig(request);
        return Result.success(id);
    }

    @PostMapping("/update")
    public Result<Boolean> updateConfig(@RequestBody @Valid KnowledgeConfigUpdateRequest request) {
        knowledgeConfigBiz.updateConfig(request);
        return Result.success(true);
    }

    @PostMapping("/delete")
    public Result<Boolean> deleteConfig(@RequestParam("id") Long id) {
        knowledgeConfigBiz.deleteConfig(id);
        return Result.success(true);
    }

    @GetMapping("/get")
    public Result<KnowledgeConfigVO> getConfig(@RequestParam("id") Long id) {
        KnowledgeConfigVO vo = knowledgeConfigBiz.getConfig(id);
        return Result.success(vo);
    }

    @GetMapping("/page")
    public Result<PageResponse<KnowledgeConfigVO>> pageConfig(KnowledgeConfigPageRequest request) {
        PageResponse<KnowledgeConfigVO> page = knowledgeConfigBiz.pageConfig(request);
        return Result.success(page);
    }
}
```

### KnowledgeConfigBiz

```java
@Component @Slf4j
public class KnowledgeConfigBiz {

    @Resource
    private KnowledgeConfigService knowledgeConfigService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static final String CONFIG_CACHE_PREFIX = "ai:knowledge:config:";
    private static final long CONFIG_CACHE_TTL_MINUTES = 30;

    public Long createConfig(KnowledgeConfigCreateRequest request) {
        return knowledgeConfigService.create(request);
    }

    public void updateConfig(KnowledgeConfigUpdateRequest request) {
        knowledgeConfigService.update(request);
        // 变更时主动删除缓存（Cache Aside）
        evictConfigCache(request.getId());
    }

    public void deleteConfig(Long id) {
        knowledgeConfigService.delete(id);
        evictConfigCache(id);
    }

    public KnowledgeConfigVO getConfig(Long id) {
        // 先查缓存
        String cacheKey = CONFIG_CACHE_PREFIX + id;
        String cached = stringRedisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return JSON.parseObject(cached, KnowledgeConfigVO.class);
        }
        // 未命中 → 查库 → 回填缓存
        KnowledgeConfigVO vo = knowledgeConfigService.getById(id);
        if (vo != null) {
            stringRedisTemplate.opsForValue().set(cacheKey,
                JSON.toJSONString(vo), CONFIG_CACHE_TTL_MINUTES, TimeUnit.MINUTES);
        }
        return vo;
    }

    public PageResponse<KnowledgeConfigVO> pageConfig(KnowledgeConfigPageRequest request) {
        return knowledgeConfigService.page(request);
    }

    private void evictConfigCache(Long configId) {
        stringRedisTemplate.delete(CONFIG_CACHE_PREFIX + configId);
        log.info("[ConfigCache] 缓存已清除 configId={}", configId);
    }
}
```

### KnowledgeConfigCreateRequest

```java
@Data
public class KnowledgeConfigCreateRequest {

    @NotBlank(message = "知识库名称不能为空")
    @Length(max = 128, message = "知识库名称不超过128字")
    private String datasetName;

    @NotBlank(message = "查询SQL不能为空")
    private String querySql;

    @NotBlank(message = "源数据ID字段不能为空")
    @Length(max = 64)
    private String sourceIdField;

    @NotBlank(message = "内容模板不能为空")
    private String contentTemplate;

    @NotBlank(message = "分块模式不能为空")
    private String chunkMode;             // automatic / custom

    private String chunkSeparator;        // 自定义时必填
    private Integer chunkMaxTokens;       // 自定义时必填

    @NotBlank(message = "索引方式不能为空")
    private String indexingTechnique;     // high_quality / economy

    private Integer syncEnabled;          // 0-禁用 1-启用，默认1
    private String remark;
}
```

### KnowledgeConfigServiceImpl（DO↔VO 转换边界）

```java
@Service @Slf4j
public class KnowledgeConfigServiceImpl implements KnowledgeConfigService {

    @Resource
    private KnowledgeConfigMapper knowledgeConfigMapper;

    @Override
    public Long create(KnowledgeConfigCreateRequest request) {
        KnowledgeConfigDO configDO = new KnowledgeConfigDO();
        configDO.setDatasetName(request.getDatasetName());
        configDO.setQuerySql(request.getQuerySql());
        configDO.setSourceIdField(request.getSourceIdField());
        configDO.setContentTemplate(request.getContentTemplate());
        configDO.setChunkMode(request.getChunkMode());
        configDO.setChunkSeparator(request.getChunkSeparator());
        configDO.setChunkMaxTokens(request.getChunkMaxTokens());
        configDO.setIndexingTechnique(request.getIndexingTechnique());
        configDO.setSyncEnabled(request.getSyncEnabled() != null ? request.getSyncEnabled() : 1);
        configDO.setRemark(request.getRemark());
        knowledgeConfigMapper.insert(configDO);
        return configDO.getId();
    }

    @Override
    public KnowledgeConfigVO getById(Long id) {
        KnowledgeConfigDO configDO = knowledgeConfigMapper.selectById(id);
        return convertToVO(configDO);     // DO → VO 转换
    }

    @Override
    public PageResponse<KnowledgeConfigVO> page(KnowledgeConfigPageRequest request) {
        Page<KnowledgeConfigDO> page = new Page<>(request.getPageNo(), request.getPageSize());
        IPage<KnowledgeConfigDO> result = knowledgeConfigMapper.selectPageByCondition(page, request);
        return PageResponse.of(result, this::convertToVO);
    }

    /** DO → VO 转换（DO 不出 dal 层） */
    private KnowledgeConfigVO convertToVO(KnowledgeConfigDO configDO) {
        if (configDO == null) return null;
        KnowledgeConfigVO vo = new KnowledgeConfigVO();
        vo.setId(configDO.getId());
        vo.setDatasetId(configDO.getDatasetId());
        vo.setDatasetName(configDO.getDatasetName());
        vo.setSourceIdField(configDO.getSourceIdField());
        vo.setContentTemplate(configDO.getContentTemplate());
        vo.setChunkMode(configDO.getChunkMode());
        vo.setIndexingTechnique(configDO.getIndexingTechnique());
        vo.setSyncEnabled(configDO.getSyncEnabled());
        vo.setRemark(configDO.getRemark());
        vo.setCreateTime(configDO.getCreateTime());
        vo.setUpdateTime(configDO.getUpdateTime());
        // ⚠️ 不返回 querySql（包含敏感 SQL 逻辑）
        return vo;
    }
}
```

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 技术规约 → `.ai-harness/04_tech_std.md`
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）
- [ ] 入参校验（@Valid + @NotBlank/@NotNull）
- [ ] 统一返回体（Result.success / Result.fail）
- [ ] 异常处理（BusinessException，不暴露堆栈）
- [ ] 日志输出（@Slf4j 占位符，不拼接字符串）
- [ ] DO↔DTO 在 Service 层转换，DO 不出 dal 层
- [ ] 分页使用 IPage + Page
- [ ] 配置变更时主动删除 Redis 缓存
- [ ] 软删除（is_deleted = 0 过滤）
- [ ] 写 POST / 读 GET
- [ ] 敏感信息不暴露（不记录 API Key / query_sql 不在响应中暴露）
- [ ] 无魔法值
- [ ] Harness 代码未修改
