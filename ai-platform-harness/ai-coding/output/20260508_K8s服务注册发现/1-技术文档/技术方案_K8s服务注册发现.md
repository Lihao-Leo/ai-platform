# 技术方案：K8s 服务注册与发现

## 一、项目概述

- **背景**：当前 ai-gateway 使用 Spring Cloud LoadBalancer（`lb://`）进行服务发现，ai-knowledge-server 使用硬编码 `localhost:9005`。迁移到 K8s 后，应使用 K8s DNS 原生服务发现，去除 Spring Cloud 注册中心依赖。
- **目标**：移除 LoadBalancer / OpenFeign 依赖，路由 URI 改为 K8s Service DNS 格式，代码与 K8s 部署解耦。

## 二、系统架构

### 改动前
```
ai-gateway → Spring Cloud LoadBalancer → lb://ai-open-server
ai-gateway → 硬编码 → http://localhost:9005
```

### 改动后
```
ai-gateway → K8s DNS → http://ai-open-server:8080
ai-gateway → K8s DNS → http://ai-knowledge-server:9005
```

### 涉及模块

```
ai-gateway/
├── pom.xml                          ← 修改：移除 loadbalancer / openfeign 依赖
├── config/application-gateway.yml   ← 修改：lb:// → http://k8s-service:port
└── config/application-prod.yml      ← 修改：按环境配置 K8s service 地址

ai-knowledge-server/
└── （无需改动，本身是被动路由目标）
```

## 三、API 接口设计

本次无新增 API 接口，仅修改内部路由配置。

路由变更：

| 路由 ID | 改动前 URI | 改动后 URI |
|---|---|---|
| ai-open-server | `lb://ai-open-server` | `http://ai-open-server:8080` |
| ai-knowledge-server | `http://localhost:9005` | `http://ai-knowledge-server:9005` |

## 四、数据库设计

不涉及。

## 五、核心流程

### 5.1 移除依赖（pom.xml）

```
1. 移除 spring-cloud-starter-loadbalancer
2. 移除 spring-cloud-starter-openfeign
3. spring-cloud-dependencies BOM 保留（gateway 仍需要）
```

### 5.2 路由配置调整（application-gateway.yml）

```
1. ai-open-server: lb://ai-open-server → http://ai-open-server:8080
2. ai-knowledge-server: http://localhost:9005 → http://ai-knowledge-server:9005
3. 环境差异化：通过 Apollo 或 profile 覆盖 K8s service 地址
```

### 5.3 环境配置策略

```
本地开发 → application-testnew.yml → localhost + 端口直连
K8s 部署 → application-prod.yml → K8s service DNS（同 namespace 用短名）
```

## 六、配置与部署

### 需要新增/修改的配置

**application-gateway.yml（默认模板）：**
```yaml
spring.cloud.gateway.routes:
  - id: ai-open-server
    uri: ${app.route.ai-open-server:http://ai-open-server:8080}
  - id: ai-knowledge-server
    uri: ${app.route.ai-knowledge-server:http://ai-knowledge-server:9005}
```

**application-testnew.yml（本地开发）：**
```yaml
app:
  route:
    ai-open-server: http://localhost:9001
    ai-knowledge-server: http://localhost:9005
```

**application-prod.yml（K8s 环境）：**
```yaml
# 默认值即为 K8s DNS，无需额外配置
# 如需跨 namespace：http://ai-open-server.example.svc.cluster.local:8080
```

### K8s 部署注意事项
- 所有服务部署在同一 namespace 时，用短服务名即可
- 跨 namespace 需用 FQDN：`<svc>.<ns>.svc.cluster.local`
- K8s Service 名称需与配置中一致
