# 04 技术规约（MySQL + Redis + RocketMQ）

## 🗄️ MySQL

### BaseDO 基类

所有 DO 继承 `BaseDO`（ps.lylb.ai.knowledge.model），自带字段：

| 字段 | Java 类型 | 列名 | 说明 |
|---|---|---|---|
| id | Long | id | 主键，雪花算法 |
| createTime | LocalDateTime | create_time | DEFAULT CURRENT_TIMESTAMP |
| updateTime | LocalDateTime | update_time | ON UPDATE CURRENT_TIMESTAMP |
| createBy | String | create_by | MetaObjectHandler 填充 |
| updateBy | String | update_by | MetaObjectHandler 填充 |

> BaseDO 字段不需要 `@TableField`，MyBatis-Plus 自动映射。

### DO 实体模板

```java
@TableName("table_name")
@Data
@EqualsAndHashCode(callSuper = true)        // ⚠️ 必须加
public class XxxDO extends BaseDO {

    @TableField("name")
    private String name;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;              // 统一 isDeleted，不是 deleted
}
```

- 所有业务字段**必须** `@TableField("column_name")`
- 逻辑删除：`isDeleted`（列名 `is_deleted`），值 0=正常 / 1=删除
- 布尔/状态字段统一用 `Integer`，不用 Boolean

### 枚举值规范

| 场景 | 值 |
|---|---|
| 逻辑删除 | 0=正常，1=删除 |
| 启用状态 | 0=禁用，1=启用 |
| 同步状态 | 0=待同步，1=同步中，2=成功，3=失败 |
| 重试状态 | 0=待重试，1=已重试，2=已忽略 |

### DDL 模板

```sql
CREATE TABLE `table_name` (
    `id`          BIGINT       NOT NULL COMMENT '主键',
    -- 业务字段 --
    `name`        VARCHAR(100) NOT NULL DEFAULT '' COMMENT '名称',
    `status`      TINYINT      NOT NULL DEFAULT 0  COMMENT '状态: 0-xxx 1-xxx',
    -- 基类字段 --
    `is_deleted`  TINYINT      NOT NULL DEFAULT 0  COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='表注释';
```

规则：所有字段 `NOT NULL` + `DEFAULT` / `utf8mb4` / `InnoDB` / 每表每字段必须有 `COMMENT`。

### 索引规范

#### 命名

| 类型 | 格式 | 示例 |
|---|---|---|
| 普通索引 | `idx_{表名}_{列名}` | `idx_knowledge_config_dataset_id` |
| 唯一索引 | `uk_{表名}_{列名}` | `uk_document_mapping_source_id` |
| 联合索引 | `idx_{表名}_{列1}_{列2}` | `idx_sync_record_status_create_time` |

#### 规则

1. WHERE 条件列考虑索引
2. 联合索引遵循最左前缀，区分度高的列放左
3. **禁止**在低基数列建单列索引（如 is_deleted）
4. 单表索引不超过 5 个
5. ORDER BY / GROUP BY 列考虑纳入联合索引
6. 外键关联列**必须**建索引

### Mapper 接口

```java
@Mapper
public interface XxxMapper extends BaseMapper<XxxDO> {
    IPage<XxxDO> selectPageByCondition(Page<XxxDO> page,
                                        @Param("request") XxxQueryRequest request);
}
```

- 分页签名：`IPage<DO> method(Page<DO> page, @Param params)`
- 简单查询用 BaseMapper 内置方法
- 复杂查询写 XML（resources/mapper/XxxMapper.xml）

### XML Mapper

```xml
<select id="selectPageByCondition" resultType="...XxxDO">
    SELECT * FROM table_name
    WHERE is_deleted = 0
    <if test="request.keyword != null and request.keyword != ''">
        AND name LIKE CONCAT('%', #{request.keyword}, '%')
    </if>
    ORDER BY create_time DESC
</select>
```

- 参数用 `#{}`，**禁止 `${}`**
- 所有查询**必须** `WHERE is_deleted = 0`
- LIKE 用 `CONCAT('%', #{xxx}, '%')`
- 分页由 MyBatis-Plus 插件处理，XML 只写查询逻辑

### 核心表

各服务的表结构详见对应项目的 `.map/L3-INFRASTRUCTURE.md`。

---

## 🔴 Redis

### Key 命名规范

格式：`ai:{service}:{module}:{identifier}`

| 服务 | service 值 | 示例 |
|---|---|---|
| ai-gateway | `gateway` | `ai:gateway:ratelimit:dify_001` |
| ai-knowledge-server | `knowledge` | `ai:knowledge:config:123456` |

- 全小写，用 `:` 分隔层级
- identifier 用具体业务 ID，**禁止**无意义占位
- Key 总长度**不超过** 128 字节

### 使用场景

**限流（ai-gateway）：**

| Key | 类型 | 说明 |
|---|---|---|
| `ai:gateway:ratelimit:{callerId}` | String（Lua 令牌桶） | 按 callerId 分级限流 |

Lua 令牌桶参数：Dify 100 QPS / B端 50 / C端 200 / 默认 20

**缓存（ai-knowledge-server）：**

| Key | 类型 | TTL | 说明 |
|---|---|---|---|
| `ai:knowledge:config:{configId}` | Hash | 30 min | 知识库配置缓存 |
| `ai:knowledge:apikey:{apiKey}` | String | 10 min | API Key → callerId 映射 |
| `ai:knowledge:sync:lock:{configId}` | String | 30 min | 同步任务分布式锁 |

**缓存更新策略：**

| 场景 | 策略 |
|---|---|
| 配置变更 | 更新时主动删除缓存（Cache Aside） |
| API Key 变更 | 更新时主动删除缓存 |
| 同步锁 | SETNX + TTL，任务结束主动删除 |

### 序列化

- Value 使用 **JSON 字符串**（Jackson），不用 Java 序列化
- **禁止**将 DO 对象直接存入 Redis

### TTL 约定

| 场景 | TTL |
|---|---|
| 业务缓存 | 10 ~ 30 min |
| 限流计数 | 按令牌桶窗口自动过期 |
| 分布式锁 | 不超过 30 min |

> 所有 Key **必须**设置 TTL，禁止永不过期。

### 🚫 禁止

- **禁止**大 Key（单个 Value 不超过 1MB）
- **禁止** `KEYS *` 命令（用 `SCAN` 替代）
- **禁止**将 DO 对象直接缓存
- **禁止**在 Gateway 中使用阻塞式 Redis 操作（用 ReactiveRedisTemplate）
- **禁止**缓存敏感信息（密码、Token、密钥原文）
- **禁止**在 `@Transactional` 方法内执行缓存操作（事务回滚后缓存不会回滚）
- **禁止**永不过期的业务缓存，所有 Key 必须设置 TTL

---

## ⚡ 运行时规则

### 数据库调用

| 规则 | 说明 |
|------|------|
| 写操作涉及并发竞争必须加锁 | 悲观锁或乐观锁，注释说明选择原因 |
| 禁止循环内查询（N+1） | 改为批量查询 `findAllByIds` |
| 批量写入必须分批 | 每批 ≤ 500 条 |
| 查询必须设超时 | MyBatis-Plus 全局超时或 SQL Hint |

### 缓存调用

| 规则 | 说明 |
|------|------|
| 缓存读取必须有降级 | cache miss 走 DB，不返回错误 |
| 缓存写入必须设 TTL | 禁止永不过期 |
| 事务内禁止操作缓存 | commit 之后再更新缓存 |
| key 命名遵循规范 | `ai:{service}:{module}:{identifier}` |

### 外部 HTTP 调用

| 规则 | 说明 |
|------|------|
| 必须设置超时 | connectTimeout + readTimeout |
| 必须配置重试 | 指数退避，最大重试 3 次 |
| 重试仅限幂等接口 | GET 或业务幂等的 POST |
| 必须处理限流 | 429 响应自动退避重试 |
| 必须记录日志 | 请求参数 + 响应状态 + 耗时 |

### 性能基线

| 操作类型 | P99 目标 | 超出时排查 |
|---------|---------|-----------|
| Redis 读写 | ≤ 5ms | 网络或大 Key |
| MySQL 单次查询 | ≤ 30ms | 检查索引，开启慢查询日志 |
| 外部 HTTP 调用 | ≤ 500ms | 检查超时配置和下游服务 |
| 主链路整体 P99 | ≤ 1000ms | 做性能剖析，找最大耗时点 |

### 🚫 禁止

```
FORBIDDEN: for 循环内调用 mapper.selectById()（N+1，改为 findAllByIds）
FORBIDDEN: 外部 HTTP 调用无超时配置
FORBIDDEN: @Transactional 方法内调用 redisTemplate.set()
FORBIDDEN: catch 块为空（必须 log + rethrow 或 log + 降级）
FORBIDDEN: 主链路中 CompletableFuture.get() 等待异步结果
```

---

## 📨 RocketMQ

### Topic 命名规范

格式：`AI_{SERVICE}_{EVENT}`

| 服务 | SERVICE 值 | 示例 |
|---|---|---|
| ai-knowledge-server | `KNOWLEDGE` | `AI_KNOWLEDGE_SYNC_COMPLETED` |
| ai-gateway | `GATEWAY` | `AI_GATEWAY_ACCESS_EVENT` |

- 全大写，下划线分隔
- 名称体现**事件语义**（过去时/状态），不体现动作

### Consumer Group 命名

格式：`CG_{SERVICE}_{TOPIC简述}`（示例：`CG_KNOWLEDGE_SYNC_EVENT`）

- 同一 Consumer Group 内的消费逻辑必须一致
- **禁止**一个 Group 订阅不同 Topic

### 消息格式

**Body** — 统一 JSON，包含 `eventType` + 业务数据：

```json
{
    "eventType": "SYNC_COMPLETED",
    "configId": 123456,
    "status": 2,
    "totalCount": 100,
    "successCount": 95,
    "failCount": 5,
    "timestamp": 1714492800000
}
```

**Key** — 用业务 ID 作为 Message Key：`message.setKeys(String.valueOf(configId));`

**Tag** — 同一 Topic 下的消息过滤：

```
Topic: AI_KNOWLEDGE_SYNC_EVENT
├── Tag: SYNC_STARTED
├── Tag: SYNC_COMPLETED
└── Tag: SYNC_FAILED
```

### 使用场景

| Topic | Tag | 触发时机 | 生产者 | 消费者 |
|---|---|---|---|---|
| `AI_KNOWLEDGE_SYNC_EVENT` | SYNC_STARTED | 同步任务开始 | KnowledgeSyncBiz | — |
| `AI_KNOWLEDGE_SYNC_EVENT` | SYNC_COMPLETED | 同步任务完成 | KnowledgeSyncBiz | 通知服务/日志 |
| `AI_KNOWLEDGE_SYNC_EVENT` | SYNC_FAILED | 同步任务失败 | KnowledgeSyncBiz | 告警服务 |

### 消费端示例

```java
@Component @Slf4j
@RocketMQMessageListener(
    topic = "AI_KNOWLEDGE_SYNC_EVENT",
    consumerGroup = "CG_KNOWLEDGE_SYNC_EVENT",
    selectorExpression = "SYNC_COMPLETED || SYNC_FAILED"
)
public class SyncEventConsumer implements RocketMQListener<String> {
    @Override
    public void onMessage(String message) {
        // 解析 JSON，处理事件
    }
}
```

### 异常处理

| 场景 | 做法 |
|---|---|
| 消费失败 | 抛异常触发重试，最多重试 3 次 |
| 重试耗尽 | 记录到 sync_fail_detail 表，人工处理 |
| 重复消费 | 消费端做幂等（根据 configId + timestamp 去重） |

### 🚫 禁止

- **禁止**传输大文件/大文本（单消息不超过 4MB）
- **禁止**在消费者中做耗时阻塞操作
- **禁止** Topic 数量超过 20 个
- **禁止**生产者同步发送非关键消息（用 asyncSend）
