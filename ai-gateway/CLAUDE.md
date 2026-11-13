# ai-gateway

## 第一步
读取 `../ai-platform-harness/CLAUDE.md` 获取完整工作流、规范索引和工具箱。

## 规范
本项目遵循 Harness 工程规范，详见 `../ai-platform-harness/.ai-harness/` 各文档。

## 项目画像
首次接触本项目时，先加载 `.map/L0-OVERVIEW.md`，再根据任务类型按需加载 L1-L3。

## 服务信息
- 端口：8080
- 技术栈：Java 11 + Spring Cloud Gateway + R2DBC + Redis + Caffeine
- 架构：Controller + Global Filter（RequestLog → RateLimiter → ApiAuth）
