# ai-knowledge-server

## 第一步
读取 `../ai-platform-harness/CLAUDE.md` 获取完整工作流、规范索引和工具箱。

## 规范
本项目遵循 Harness 工程规范，详见 `../ai-platform-harness/.ai-harness/` 各文档。

## 项目画像
首次接触本项目时，先加载 `.map/L0-OVERVIEW.md`，再根据任务类型按需加载 L1-L3。

## 服务信息
- 端口：9005，Context Path：/ai/knowledge
- 技术栈：Java 11 + Spring Boot 2.6.6 + MyBatis-Plus + Redis + PowerJob
- 分层：Controller → Biz → Service → Mapper
