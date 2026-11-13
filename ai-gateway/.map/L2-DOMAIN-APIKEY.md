# L2 领域层 — API Key 管理

> 状态：确认
> 更新记录：
> - 2026-05-11：初始生成
> - 2026-05-13：从 L1 下沉 Controller 方法表到此

## Controller 方法

| 方法 | HTTP | 路径 | 调用目标 |
|------|------|------|---------|
| create | POST | /admin/apikey/create | ApiKeyConfigService.create |
| update | POST | /admin/apikey/update | ApiKeyConfigService.update |
| delete | POST | /admin/apikey/delete/{id} | ApiKeyConfigService.deleteById |
| getById | GET | /admin/apikey/{id} | ApiKeyConfigService.getById |
| page | POST | /admin/apikey/page | ApiKeyConfigService.page |

## 领域模型

| 模型 | 表名 | 用途 | 源码路径 |
|------|------|------|---------|
| ApiKeyConfig | ews_ai_api_key_config | API Key 配置（apiKey, callerId, callerName, rateLimit, ipWhitelist） | model/entity/ |

## 调用链

```
ApiKeyConfigController → ApiKeyConfigService → ApiKeyConfigRepository（R2DBC）
                                              ↘ Redis（缓存失效）

请求鉴权链路：
ApiWebFilter → ApiKeyService → Redis 缓存（TTL 10min, SingleFlight） → ApiKeyConfigRepository
```

| 调用方 | 职责 | 关键行为 |
|--------|------|---------|
| ApiKeyConfigService | API Key CRUD | 生成 ak-{32位} + caller_{uuid}，写操作清缓存 |
| ApiKeyService | API Key 校验 | Redis 缓存 + SingleFlight 防穿透，缓存未命中查库 |

## Repository

| Repository | 数据库访问方式 | 说明 |
|------------|--------------|------|
| ApiKeyConfigRepository | R2DBC（响应式） | 单表 CRUD，逻辑删除 |
