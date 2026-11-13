-- ==============================================
-- 知识库文档聚合功能 - 表结构变更
-- 日期：2026-05-19
-- 执行顺序：先执行此DDL，再部署代码
-- ==============================================

-- 1. 配置表新增聚合字段
ALTER TABLE ews_ai_knowledge_config
  ADD COLUMN group_field VARCHAR(100) DEFAULT NULL COMMENT '分组字段名（SQL列名），为空则逐条模式' AFTER content_template,
  ADD COLUMN group_template TEXT DEFAULT NULL COMMENT '组内记录渲染模板' AFTER group_field,
  ADD COLUMN group_max_records INT DEFAULT 100 COMMENT '聚合文档单文档最大记录数' AFTER group_template;

-- 2. 映射表新增同步模式字段
ALTER TABLE ews_ai_knowledge_document_mapping
  ADD COLUMN sync_mode VARCHAR(20) DEFAULT 'PER_RECORD' COMMENT '同步模式：PER_RECORD逐条 / AGGREGATED聚合' AFTER sync_status;
