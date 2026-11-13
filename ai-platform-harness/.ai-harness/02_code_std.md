# 02 编码规范

## 📐 基础约定

- Java 11 — 禁用 record、text blocks、switch 表达式等 14+ 特性
- 编码 UTF-8
- 配置中心用 Apollo，**禁用 Nacos**

## 🏷️ 命名规范

| 类型 | 命名格式 | 示例 |
|---|---|---|
| Controller | `XxxController` | `KnowledgeConfigController` |
| Biz | `XxxBiz` | `KnowledgeConfigBiz` |
| Service 接口 | `XxxService` | `KnowledgeConfigService` |
| Service 实现 | `XxxServiceImpl` | `KnowledgeConfigServiceImpl` |
| DO | `XxxDO` | `KnowledgeConfigDO` |
| Mapper | `XxxMapper` | `KnowledgeConfigMapper` |
| 创建/更新请求 | `XxxRequest` | `KnowledgeConfigRequest` |
| 分页查询请求 | `XxxQueryRequest` | `KnowledgeConfigQueryRequest` |
| 响应 | `XxxResponse` | `KnowledgeConfigResponse` |
| Gateway Filter | `XxxFilter` | `ApiWebFilter` |

方法前缀：`get`（单条）/ `list`（列表）/ `page`（分页）/ `create` / `update` / `deleteById` / `is` / `has` / `convert`

## 💉 依赖注入

```java
@Resource    // ✅ 统一使用
@Autowired   // ❌ 禁止
```

## 🧩 Lombok 使用

| 注解 | 场景 |
|---|---|
| `@Data` | DTO (Request/Response) |
| `@Data` + `@EqualsAndHashCode(callSuper = true)` | DO（继承 BaseDO **必须加**） |
| `@Getter` | 只需 getter 的类（如 BusinessException） |
| `@Slf4j` | 所有 Controller / Service / Biz / Filter |
| `@Builder` + `@NoArgsConstructor` + `@AllArgsConstructor` | Response DTO |

## 📋 各层注解速查

| 层 | 注解 |
|---|---|
| Controller | `@RestController` `@RequestMapping` `@Slf4j` |
| Biz | `@Service` `@Slf4j` |
| Service Impl | `@Service` `@Slf4j` |
| Mapper | `@Mapper` |
| DO | `@Data` `@EqualsAndHashCode(callSuper = true)` `@TableName` |
| Gateway Filter | `@Component` `@Slf4j` |

## 🔄 Biz vs Service 选择

| 场景 | 调用链 |
|---|---|
| 单表 CRUD、简单业务 | Controller → Service |
| 组合多个 Service | Controller → Biz → Service |
| 外部调用 + 本地事务 | Controller → Biz → Service + integration |

## ↔️ DO 与 DTO 转换边界

```
Mapper 返回 DO → Service 层 convert() 转 Response → Controller/Biz 只处理 Response
```

- DO **禁止**出现在 Controller、Biz 方法签名中
- convert() 写在 ServiceImpl 内，用 `private` 方法

## 📅 日期处理

Jackson 配置 `write-dates-as-timestamps: true`，Response 日期字段统一用 `Long`（时间戳），不用 `LocalDateTime`。

## 🚫 空值与集合约定

| 场景 | 做法 |
|---|---|
| 单条查询不存在 | `throw new BusinessException("数据不存在")` |
| 列表无数据 | 返回空集合，不返回 null |
| 分页无数据 | `PageResponse.of(0, Collections.emptyList())` |

## 📐 类内代码顺序

```java
// 1. 依赖注入字段
// 2. 公有方法（按接口方法顺序）
// 3. 私有方法（convert / build）
```
