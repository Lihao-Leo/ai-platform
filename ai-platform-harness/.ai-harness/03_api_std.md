# 03 API 规范

## 📡 服务职责与调用关系

- **ai-gateway** — 对外统一入口，路由到 ai-open-server 和 ai-knowledge-server
- **ai-knowledge-server** — 内部服务，支持网关路由访问 + 管理后台/PowerJob 直接调用

## 📨 统一响应格式

```json
// 成功
{ "code": 200, "msg": "success", "data": {} }

// 失败
{ "code": 400, "msg": "具体错误信息", "data": null }
```

工厂方法：
- `Result.success(data)` → code=200
- `Result.fail(msg)` → code=400
- `Result.fail(code, msg)` → 自定义 code

## 🚦 错误码

| code | 含义 | 触发场景 |
|---|---|---|
| 200 | 成功 | |
| 400 | 业务异常 | BusinessException 被 GlobalExceptionHandler 捕获 |
| 401 | 认证失败 | Gateway ApiWebFilter |
| 429 | 限流 | Gateway ApiRateLimiterFilter（HTTP 状态码也返回 429） |
| 503 | 服务不可用 | 下游服务超时或无法连接（Gateway httpclient 超时兜底） |

> 正常响应 HTTP 200；业务异常/校验失败 HTTP 400；系统错误 HTTP 500；限流 HTTP 429。
> 响应 body 均包含 `code` 字段用于业务状态区分。

## 🛣️ ai-knowledge-server 路由（写 POST / 读 GET）

| 操作 | Method | Path | 说明 |
|---|---|---|---|
| 创建 | POST | `/{module}/create` | `@RequestBody @Valid`，返回 `Result<Long>` |
| 更新 | POST | `/{module}/update` | `@RequestBody @Valid`，返回 `Result<Void>` |
| 删除 | POST | `/{module}/delete/{id}` | `@PathVariable`，返回 `Result<Void>` |
| 单条查询 | GET | `/{module}/{id}` | `@PathVariable` |
| 分页查询 | POST | `/{module}/page` | `@RequestBody @Valid` |

- context-path: `/ai/knowledge`（Controller **不加**此前缀）
- **禁用** PUT / DELETE 方法

## 🛣️ ai-gateway 路由

```yaml
# application-gateway.yml
spring.cloud.gateway.routes:
  - id: ai-open-server
    uri: lb://ai-open-server
    predicates:
      - Path=/api/server/**
    filters:
      - StripPrefix=1
  - id: ai-knowledge-server
    uri: http://localhost:9005
    predicates:
      - Path=/api/knowledge/**
    filters:
      - RewritePath=/api/knowledge/(?<segment>.*), /ai/knowledge/${segment}
```

## 📄 分页

- 请求：继承 `BasePageRequest`（pageNum=1 / pageSize=10，最大 500）
- 响应：`PageResponse<T>` — `{ "total": 100, "list": [] }`
- 工厂方法：`PageResponse.of(total, list)`

## 📋 请求头

### 外部 → Gateway（必传）

| Header | 说明 |
|---|---|
| `X-API-Key` | API 认证密钥 |
| `Content-Type` | application/json |

### Gateway → 下游（自动注入）

| Header | 注入方 |
|---|---|
| `X-Caller-Id` | ApiWebFilter |
| `X-Trace-Id` | RequestLogFilter |

## ✅ 参数校验

Controller 方法参数**必须**加 `@RequestBody @Valid`：

```java
@NotBlank(message = "名称不能为空")
@Size(max = 100, message = "长度不能超过100")
@NotNull(message = "状态不能为空")
```

校验失败响应（GlobalExceptionHandler 拼接字段错误）：
```json
{ "code": 400, "msg": "knowledgeName: 名称不能为空; syncEnabled: 状态不能为空", "data": null }
```

## 🚫 Gateway 错误响应

Gateway 的 GlobalErrorHandler **不用 Result 类**，用 `HashMap` + `fastjson`：

```json
{ "code": 500, "msg": "服务异常" }
```

> 注意：没有 `data` 字段。

## 🆔 ID 传递

| 场景 | 方式 |
|---|---|
| 查询 / 删除 | `@PathVariable Long id` |
| 创建 | RequestBody 不传 id |
| 更新 | RequestBody 必传 id |
