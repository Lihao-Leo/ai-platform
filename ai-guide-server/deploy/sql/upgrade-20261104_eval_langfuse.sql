-- =====================================================================
-- 升级脚本：评测体系 Langfuse 改造 T0（2026-11-04）
-- 技术方案：ai-platform-harness/ai-coding/output/20261103_Langfuse评测体系/1-技术文档/技术方案_Langfuse评测体系.md
-- 内容：eval_case 扩列（主数据扩展）/ eval_result 加 run 关联 / trace_log 加 source /
--       新增反馈表 ews_ai_feedback
-- 注意：ALTER 语句不可重复执行（重复执行报 Duplicate column 属预期）
-- =====================================================================

-- 1. 评测用例表：expected_output/metadata 落库（DB 为评测集主数据），langfuse 投影关联列
ALTER TABLE `ews_ai_eval_case`
  ADD COLUMN `expected_output`    varchar(1000) NOT NULL DEFAULT '' COMMENT '要点式参考答案(judge 评测用,可空)',
  ADD COLUMN `metadata`           varchar(2000) NOT NULL DEFAULT '' COMMENT '元数据JSON(expectedGrade/expectedBehavior/turnScript/judgeCriteria/sid等)',
  ADD COLUMN `langfuse_item_id`   varchar(64)   DEFAULT NULL COMMENT 'Langfuse DatasetItem ID(同步器回写,run-item 关联依赖)',
  ADD COLUMN `langfuse_synced_at` datetime      DEFAULT NULL COMMENT '最近同步至 Langfuse 时间';

-- 2. 评测结果表：关联 Langfuse Dataset Run
ALTER TABLE `ews_ai_eval_result`
  ADD COLUMN `dataset_run_id` varchar(64) NOT NULL DEFAULT '' COMMENT 'Langfuse Dataset Run ID';

-- 3. 问答链路日志：流量来源标记（app=线上 / eval=评测自产，采样器排除 eval 防自污染）
ALTER TABLE `ews_ai_trace_log`
  ADD COLUMN `source` varchar(16) NOT NULL DEFAULT 'app' COMMENT '流量来源: app=线上 eval=评测';
UPDATE `ews_ai_trace_log` SET `source` = 'app' WHERE `source` IS NULL OR `source` = '';

-- 4. 用户反馈表（差评采集数据源；trace_id 幂等）
CREATE TABLE IF NOT EXISTS `ews_ai_feedback` (
  `id`          bigint       NOT NULL COMMENT '主键(雪花)',
  `trace_id`    varchar(64)  NOT NULL DEFAULT '' COMMENT '关联 ews_ai_trace_log.trace_id',
  `session_id`  varchar(64)  NOT NULL DEFAULT '' COMMENT '会话ID',
  `user_id`     varchar(64)  NOT NULL DEFAULT '' COMMENT '用户ID',
  `store_code`  varchar(32)  NOT NULL DEFAULT '' COMMENT '门店号',
  `rating`      tinyint      NOT NULL DEFAULT '1' COMMENT '反馈: 1=差评 -1=赞',
  `reason`      varchar(255) NOT NULL DEFAULT '' COMMENT '原因标签',
  `comment`     varchar(500) NOT NULL DEFAULT '' COMMENT '用户补充说明',
  `judge_score` tinyint      DEFAULT NULL COMMENT 'judge 复核结论 1=确认差 0=误判 NULL=未复核',
  `create_by`   varchar(64)  NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_feedback_trace` (`trace_id`),
  KEY `idx_feedback_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户反馈(企微侧边栏上报)';
