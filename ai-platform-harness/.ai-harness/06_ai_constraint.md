# 06 AI 约束（生成模板 + 安全检查）

## 📝 代码生成模板

### Controller

```java
@RestController
@RequestMapping("/{module}")
@Slf4j
public class XxxController {
    @Resource
    private XxxBiz xxxBiz;

    @PostMapping("/create")
    public Result<Long> create(@RequestBody @Valid XxxCreateRequest request) {
        return Result.success(xxxBiz.create(request));
    }
    @PostMapping("/update")
    public Result<Void> update(@RequestBody @Valid XxxUpdateRequest request) {
        xxxBiz.update(request);
        return Result.success();
    }
    @PostMapping("/delete")
    public Result<Void> delete(@RequestParam Long id) {
        xxxBiz.deleteById(id);
        return Result.success();
    }
    @GetMapping("/get")
    public Result<XxxVO> getById(@RequestParam Long id) {
        return Result.success(xxxBiz.getById(id));
    }
    @GetMapping("/page")
    public Result<PageResponse<XxxVO>> page(XxxPageRequest request) {
        return Result.success(xxxBiz.page(request));
    }
}
```

> **约定**：禁用 PUT/DELETE 方法，统一用 POST（写操作）和 GET（查询操作）。删除和单条查询用 `@RequestParam`，不用 `@PathVariable`。

### Biz

```java
@Service @Slf4j
public class XxxBiz {
    private static final String CACHE_KEY_PREFIX = "ai:module:xxx:";
    private static final long CACHE_TTL_MINUTES = 30;

    @Resource
    private XxxService xxxService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public Long create(XxxCreateRequest request) {
        return xxxService.create(request);
    }
    public void update(XxxUpdateRequest request) {
        xxxService.update(request);
        deleteCache(request.getId());
    }
    public void deleteById(Long id) {
        xxxService.deleteById(id);
        deleteCache(id);
    }
    public XxxVO getById(Long id) {
        // Cache Aside：先查缓存，未命中查库并回填
        String cacheKey = CACHE_KEY_PREFIX + id;
        String cached = stringRedisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return JSON.parseObject(cached, XxxVO.class);
        }
        XxxVO vo = xxxService.getById(id);
        if (vo != null) {
            stringRedisTemplate.opsForValue().set(cacheKey, JSON.toJSONString(vo),
                    CACHE_TTL_MINUTES, TimeUnit.MINUTES);
        }
        return vo;
    }
    public PageResponse<XxxVO> page(XxxPageRequest request) {
        return xxxService.page(request);
    }

    private void deleteCache(Long id) {
        stringRedisTemplate.delete(CACHE_KEY_PREFIX + id);
    }
}
```

> **缓存约定**：读操作用 Cache Aside（先缓存后数据库），写操作（创建/更新/删除）后主动删缓存。不需要缓存的场景可省略 Redis 操作。

> 简单业务可跳过 Biz 层，Controller 直接调 Service。见 `02_code_std.md` Biz vs Service 选择。

### Service

```java
// 接口
public interface XxxService {
    Long create(XxxCreateRequest request);
    void update(XxxUpdateRequest request);
    void deleteById(Long id);
    XxxVO getById(Long id);
    PageResponse<XxxVO> page(XxxPageRequest request);
}

// 实现
@Service @Slf4j
public class XxxServiceImpl implements XxxService {
    @Resource
    private XxxMapper xxxMapper;

    @Override
    public Long create(XxxCreateRequest request) {
        XxxDO entity = new XxxDO();
        BeanUtils.copyProperties(request, entity);
        // 设置默认值（如枚举、状态）
        if (entity.getStatus() == null) { entity.setStatus(0); }
        xxxMapper.insert(entity);
        return entity.getId();
    }
    @Override
    public void update(XxxUpdateRequest request) {
        XxxDO entity = xxxMapper.selectById(request.getId());
        if (entity == null) { throw new BusinessException("数据不存在"); }
        BeanHelper.copyNonNullProperties(request, entity, "id"); // 非空拷贝，支持部分更新
        xxxMapper.updateById(entity);
    }
    @Override
    public void deleteById(Long id) { xxxMapper.deleteById(id); }
    @Override
    public XxxVO getById(Long id) {
        XxxDO entity = xxxMapper.selectById(id);
        if (entity == null) { throw new BusinessException("数据不存在"); }
        return convertToVO(entity);
    }
    @Override
    public PageResponse<XxxVO> page(XxxPageRequest request) {
        Page<XxxDO> page = new Page<>(request.getPageNum(), request.getPageSize());
        IPage<XxxDO> result = xxxMapper.selectPageByCondition(page, request);
        List<XxxVO> list = result.getRecords().stream().map(this::convertToVO).collect(Collectors.toList());
        return PageResponse.of(result.getTotal(), list);
    }
    private XxxVO convertToVO(XxxDO entity) {
        if (entity == null) { return null; }
        XxxVO vo = new XxxVO();
        BeanUtils.copyProperties(entity, vo);
        return vo;
    }
}
```

> **约定**：Service 层负责 DO ↔ VO 转换，接口不暴露 DO。更新用 `BeanHelper.copyNonNullProperties` 支持部分更新。

### DTO

```java
// CreateRequest（创建专用）
@Data
public class XxxCreateRequest {
    @NotBlank(message = "名称不能为空") @Size(max = 100)
    private String name;
}
// UpdateRequest（更新专用，id必填，其余可选）
@Data
public class XxxUpdateRequest {
    @NotNull(message = "id不能为空")
    private Long id;
    private String name; // 可选，不传则不更新
}
// PageRequest（分页查询）
@Data
public class XxxPageRequest extends BasePageRequest {
    private String keyword;
}
// VO（响应）
@Data
public class XxxVO {
    private Long id;
    private String name;
    private Long createTime;    // 时间戳，不是 LocalDateTime
}
```

### Mapper + DO + XML

```java
@TableName("table_name")
@Data @EqualsAndHashCode(callSuper = true)
public class XxxDO extends BaseDO {
    @TableField("name") private String name;
    @TableField("is_deleted") @TableLogic private Integer isDeleted;
}

@Mapper
public interface XxxMapper extends BaseMapper<XxxDO> {
    IPage<XxxDO> selectPageByCondition(Page<XxxDO> page, @Param("request") XxxQueryRequest request);
}
```
```xml
<select id="selectPageByCondition" resultType="...XxxDO">
    SELECT * FROM table_name WHERE is_deleted = 0
    <if test="request.keyword != null and request.keyword != ''">
        AND name LIKE CONCAT('%', #{request.keyword}, '%')
    </if>
    ORDER BY create_time DESC
</select>
```

## 🔒 安全检查清单

### 配置安全
- Jasypt 算法升级：`PBEWithMD5AndDES` → `PBEWITHHMACSHA512ANDAES_256`
- Jasypt 主密钥通过环境变量/启动参数传入，**不写**在配置文件中
- **禁用** Nacos

### API 安全（Gateway）
- ApiWebFilter: X-API-Key 校验 → 写 X-Caller-Id → 白名单放行
- ApiRateLimiterFilter: Redis + Lua 令牌桶，按 callerId 分级限流
- Actuator 只暴露 health/info
- CORS 限制 Origin，**禁止** `*`
- 请求体大小限制

### SQL 安全
- `#{}` **禁止** `${}`
- 复杂查询用 XML

### 依赖安全
- fastjson → Gateway GlobalErrorHandler 已使用，其他模块使用 Jackson
- java-jwt 关注 CVE
- 定期 `mvn dependency-check:check`

### 脱敏
- 500 响应**不暴露**堆栈
- Gateway **不暴露**内部地址
- 日志**不记录**敏感信息

## 🔗 跨层依赖规则

### 允许的依赖方向

```
Controller → Biz → Service → Mapper → DO
Controller → Biz → Service → Integration
Biz → Integration（外部调用）
```

### 依赖矩阵

| 调用方 | Biz | Service | Mapper | DO/PO | Integration | Request/VO |
|--------|-----|---------|--------|-------|-------------|------------|
| **Controller** | ✅ | ❌（简单业务除外） | ❌ | ❌ | ❌ | ✅ |
| **Biz** | — | ✅ | ❌ | ❌ | ✅ | ✅ |
| **Service** | — | — | ✅ | ✅（仅内部） | ✅ | ✅ |
| **Integration** | — | — | — | ❌ | — | ✅ |

### 禁止事项

```
FORBIDDEN: Controller 直接调用 Mapper
FORBIDDEN: Controller 直接调用 Integration
FORBIDDEN: Controller/Biz/Service 方法签名暴露 DO（只能用 Request/VO/DTO）
FORBIDDEN: DO/PO 出 dal 层（Service 层 convert 后返回 VO/DTO）
FORBIDDEN: Integration 层注入 Mapper 或 DO
FORBIDDEN: Biz 直接调 Mapper（必须经过 Service）
FORBIDDEN: 上层被下层 import（如 Service import Controller）
```

### 简单业务例外

简单 CRUD 可跳过 Biz 层：`Controller → Service`，但**禁止**跳过 Service 层（`Controller → Mapper`）。

## 🔍 代码扫描规则

### 🔴 Critical（必须修复）

| 规则 | 说明 |
|---|---|
| SQL 注入 | XML 中出现 `${}` |
| 跨层调用 | Controller 直接调 Mapper |
| DO 暴露 | Controller 方法签名含 DO |
| 软删除过滤 | XML 缺 `is_deleted = 0` |
| 字段名错误 | 应使用 `isDeleted`，而非 `deleted` |
| PageHelper | 应使用 IPage + Page |
| Gateway 阻塞 | Gateway 中使用 ThreadLocal 或阻塞操作 |
| Nacos | 使用了 Nacos |
| DO 缺注解 | 缺 `@EqualsAndHashCode(callSuper = true)` |
| System.out.println | 应使用 `@Slf4j` + `log` |

### 🟡 Warning（建议修复）

| 规则 | 说明 |
|---|---|
| @Autowired | 应使用 @Resource |
| PUT/DELETE | 应使用 POST |
| @RequestBody 缺 @Valid | 参数校验缺失 |
| 日志字符串拼接 | 应使用占位符 |
| fastjson（非 Gateway） | 应使用 Jackson |
| RuntimeException | 应使用 BusinessException |
| 敏感信息日志 | 不应记录 |
| Jasypt 弱算法 | 应升级 |
