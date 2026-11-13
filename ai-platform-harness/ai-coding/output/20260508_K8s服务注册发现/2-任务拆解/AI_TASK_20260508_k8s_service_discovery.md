# AI 开发任务单

## 📋 基本信息
- **需求名称**：K8s 服务注册发现 — 移除 LoadBalancer 依赖 + 路由 URI 改造
- **需求日期**：2026-05-08
- **目标服务**：☑ ai-gateway　　☐ ai-knowledge-server
- **关联技术方案**：`docs/技术方案_K8s服务注册发现.md`

## 🎯 本次需要实现的功能
1. 移除 pom.xml 中 `spring-cloud-starter-loadbalancer` 和 `spring-cloud-starter-openfeign` 依赖
2. 路由 URI 从 `lb://` 改为可配置的 `http://` 变量格式
3. 本地开发环境（testnew）使用 localhost 直连
4. 生产环境（prod）默认使用 K8s Service DNS

## 📦 需要新增/修改的文件

### ai-gateway
| 层 | 文件 | 新增/修改 |
|---|---|---|
| 配置 | pom.xml | ☐ 新增　☑ 修改 |
| 配置 | config/application-gateway.yml | ☐ 新增　☑ 修改 |
| 配置 | config/application-testnew.yml | ☐ 新增　☑ 修改 |
| 配置 | config/application-prod.yml | ☐ 新增　☑ 修改 |

### 数据库
- [ ] 新增 DDL
- [ ] 修改表结构
- [☑] 不涉及

## 🔗 调用层级图

```
改动前:
  ai-gateway → Spring Cloud LoadBalancer → lb://ai-open-server
  ai-gateway → 硬编码 → http://localhost:9005

改动后:
  ai-gateway → K8s DNS → http://ai-open-server:8080
  ai-gateway → K8s DNS → http://ai-knowledge-server:9005

配置变量化:
  uri: ${app.route.ai-open-server:http://ai-open-server:8080}
  uri: ${app.route.ai-knowledge-server:http://ai-knowledge-server:9005}
```

## 📝 核心变更

### T01: 移除 pom.xml 依赖

```xml
<!-- 删除以下两个依赖 -->
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-loadbalancer</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-openfeign</artifactId>
</dependency>
```

验收标准：
- [ ] 移除 loadbalancer 和 openfeign 依赖
- [ ] spring-cloud-dependencies BOM 保留（gateway 需要）
- [ ] `mvn compile` 编译通过

### T02: 路由 URI 改造

**application-gateway.yml（默认模板）：**
```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: ai-open-server
          uri: ${app.route.ai-open-server:http://ai-open-server:8080}
          predicates:
            - Path=/api/server/**
          filters:
            - StripPrefix=1
        - id: ai-knowledge-server
          uri: ${app.route.ai-knowledge-server:http://ai-knowledge-server:9005}
          predicates:
            - Path=/api/knowledge/**
          filters:
            - RewritePath=/api/knowledge/(?<segment>.*), /ai/knowledge/${segment}
            - AddResponseHeader=gateway,1
```

**application-testnew.yml（本地开发覆盖）：**
```yaml
app:
  route:
    ai-open-server: http://localhost:9001
    ai-knowledge-server: http://localhost:9005
```

**application-prod.yml（K8s 环境覆盖）：**
```yaml
# 默认值即为 K8s DNS，无需额外配置
# 如需跨 namespace，覆盖为 FQDN：
# app:
#   route:
#     ai-open-server: http://ai-open-server.example.svc.cluster.local:8080
```

验收标准：
- [ ] 路由 URI 使用 `${app.route.xxx:默认值}` 变量格式
- [ ] 本地 testnew profile 覆盖为 localhost 地址
- [ ] prod profile 使用 K8s DNS 默认值
- [ ] 不影响现有 Filter 链和鉴权逻辑
- [ ] `mvn compile` 编译通过

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 技术规约 → `.ai-harness/04_tech_std.md`
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）
- [ ] pom.xml 移除 loadbalancer / openfeign，编译通过
- [ ] 路由 URI 变量化，支持环境差异化配置
- [ ] 本地开发环境路由指向 localhost
- [ ] K8s 环境默认使用 K8s Service DNS
- [ ] 不影响现有鉴权、限流、日志 Filter
- [ ] Harness 代码未修改
