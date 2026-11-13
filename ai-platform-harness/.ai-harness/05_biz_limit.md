# 05 业务约束（异常 + 日志）

## 🚨 异常处理

### BusinessException（ps.lylb.ai.knowledge.util）

```java
throw new BusinessException("数据不存在");           // 默认 code=400
throw new BusinessException(code, "自定义错误信息");  // 自定义 code
```

### GlobalExceptionHandler 捕获规则

| 异常 | HTTP Status | code | msg |
|---|---|---|---|
| BusinessException | 400 | 自定义（默认 400） | 原始错误信息 |
| MethodArgumentNotValidException | 400 | 400 | `字段名: 错误信息; 字段名: 错误信息` |
| Exception（兜底） | 500 | 500 | 固定"系统错误"，**不暴露堆栈** |

### Gateway GlobalErrorHandler

- **不用 Result 类**，用 `HashMap` + `fastjson` 构造 `{code, msg}`
- 没有 data 字段

### integration 层异常

```java
// 捕获外部异常，转为 BusinessException
try {
    difyClient.createDocument(datasetId, text);
} catch (RestClientException e) {
    log.error("Dify API调用失败, datasetId={}", datasetId, e);
    throw new BusinessException("Dify 服务调用失败");
}
```

- 单条失败**不中断**同步任务，记录到 sync_fail_detail
- 重试由 Biz 层控制，不在 integration 层重试

### ⚠️ 异常处理禁止

- Controller **不** try-catch（交给 GlobalExceptionHandler）
- **不抛** RuntimeException（用 BusinessException）
- 错误信息**不暴露** SQL、堆栈、内部 IP
- **不吞**异常（catch 后至少 log.error 或向上抛）
- 同步任务循环中**不频繁抛**异常（用记录方式）

## 📝 日志规范

### 框架与级别

SLF4J + Logback，类上加 `@Slf4j`。

```yaml
# dev
logging.level.ps.lylb.ai: debug

# prod
logging.level.ps.lylb.ai: info
```

### 分层日志约定

| 层 | 记什么 | 不记什么 |
|---|---|---|
| Controller | 不打日志（异常由 GlobalExceptionHandler 记） | — |
| Service/Biz | 状态变更、外部调用 | 不重复打业务异常 |
| integration | 调用前记关键参数，失败记完整异常 | 不在循环逐条打 |
| Mapper/dal | 不打（SQL 通过 DEBUG 控制） | — |

### 同步任务日志模板

```java
log.info("同步任务开始, configId={}", configId);
log.info("阶段完成, configId={}, 耗时={}ms", configId, cost);
log.info("增量推送完成, total={}, success={}, skip={}, fail={}", total, success, skip, fail);
log.info("同步任务结束, configId={}, status={}, 耗时={}ms", configId, status, totalCost);
```

- 摘要日志用 INFO
- 逐条失败用 WARN + 写表
- **不在循环打 INFO**

### Gateway 日志

- RequestLogFilter：生成 TraceId，记录 method/path/caller/ip/status/cost
- **禁用 ThreadLocal**（Reactive 线程切换丢失），用 GatewayContext
- 异常在 GlobalErrorHandler 统一记录

### 格式规范

```java
log.info("同步完成, configId={}, count={}", configId, count);   // ✅ 占位符
log.info("同步完成, configId=" + configId);                      // ❌ 字符串拼接
log.error("调用失败, id={}", id, e);                             // ✅ 异常对象放最后
log.error("调用失败: " + e.getMessage());                        // ❌ 无堆栈
```

### TraceId 链路

Gateway 生成 → 写入 `X-Trace-Id` 请求头 → 下游 Filter 提取放入 MDC。

Logback pattern: `%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] [%X{traceId:-}] %-5level %logger{36} - %msg%n`

### ⚠️ 日志禁止

- **不记录**敏感信息（密码/Token/API Key/身份证/手机号）
- **不在循环**打 INFO
- **不拼接**用户输入（防 CRLF 注入）
- **不记录** DO 完整对象（只记关键 ID）
