-- =====================================================================
-- V3 知识生产线改造（P1）：chunk 级增量 + KO 元数据 + 质量门禁 + 审计 + Milvus 双写
-- 增量脚本：在 init.sql 基础上执行；兼容 v1（未配置 chunk_templates_json 的配置走原路径）
-- =====================================================================

-- 1. 配置表扩展：信息单元分块模板 / KO 元数据模板 / Milvus 发布开关 / 行数门禁基准
ALTER TABLE `ews_ai_knowledge_config`
    ADD COLUMN `chunk_templates_json`   TEXT    COMMENT '信息单元分块模板JSON数组:[{"key":"basic","title":"基础信息","template":"..."}],为空走v1整文档' AFTER `content_template`,
    ADD COLUMN `metadata_template_json` TEXT    COMMENT 'KO元数据模板JSON:{"brand":"{COL}","store_scope":"{COL}","status":"{COL}","source_type":"promotion"}' AFTER `chunk_templates_json`,
    ADD COLUMN `publish_milvus`         TINYINT NOT NULL DEFAULT 0 COMMENT '是否发布到Milvus向量库: 0-否 1-是' AFTER `metadata_template_json`,
    ADD COLUMN `last_row_count`         INT     NOT NULL DEFAULT 0 COMMENT '上次成功同步行数(质量门禁波动对比基准)' AFTER `publish_milvus`;

-- 2. 同步记录扩展：chunk 级计数（批次 diff 报告）
ALTER TABLE `ews_ai_knowledge_sync_record`
    ADD COLUMN `chunk_insert_count` INT NOT NULL DEFAULT 0 COMMENT 'chunk新增数' AFTER `fail_count`,
    ADD COLUMN `chunk_update_count` INT NOT NULL DEFAULT 0 COMMENT 'chunk更新数' AFTER `chunk_insert_count`,
    ADD COLUMN `chunk_delete_count` INT NOT NULL DEFAULT 0 COMMENT 'chunk删除数' AFTER `chunk_update_count`;

-- 3. chunk 级映射表（chunk 级增量核心：segment_id/chunk_hash/元数据）
CREATE TABLE IF NOT EXISTS `ews_ai_knowledge_chunk_mapping` (
    `id`             BIGINT        NOT NULL COMMENT '主键(雪花)',
    `mapping_id`     BIGINT        NOT NULL DEFAULT 0 COMMENT '关联文档映射ID(ews_ai_knowledge_document_mapping.id)',
    `config_id`      BIGINT        NOT NULL DEFAULT 0 COMMENT '同步配置ID',
    `dataset_id`     VARCHAR(64)   NOT NULL DEFAULT '' COMMENT 'Dify dataset_id',
    `source_id`      VARCHAR(128)  NOT NULL DEFAULT '' COMMENT '来源主体ID(SKU/活动编码)',
    `chunk_key`      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '块键(信息单元标识:basic/efficacy/promotion)',
    `chunk_index`    INT           NOT NULL DEFAULT 0 COMMENT '块序号(保序)',
    `segment_id`     VARCHAR(64)   NOT NULL DEFAULT '' COMMENT 'Dify segment_id',
    `chunk_hash`     VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '块哈希(md5(文本归一化+元数据))',
    `chunk_title`    VARCHAR(255)  NOT NULL DEFAULT '' COMMENT '块标题',
    `content_text`   MEDIUMTEXT    COMMENT '块文本内容',
    `metadata_json`  TEXT          COMMENT 'KO元数据JSON(brand/category/store_scope/effective_window/status/audience_tags/source_type)',
    `sync_status`    VARCHAR(20)   NOT NULL DEFAULT 'PENDING' COMMENT '同步状态: PENDING/SYNCED/FAILED/DELETED',
    `last_sync_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近同步时间',
    `is_deleted`     TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_chunk_mapping_chunk` (`mapping_id`, `chunk_key`),
    KEY `idx_chunk_mapping_config_source` (`config_id`, `source_id`),
    KEY `idx_chunk_mapping_segment` (`segment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识块级映射(chunk级增量同步)';

-- 4. 知识审计表（只插不改：配置变更/同步批次/人工操作）
CREATE TABLE IF NOT EXISTS `ews_ai_knowledge_audit` (
    `id`          BIGINT       NOT NULL COMMENT '主键(雪花)',
    `audit_type`  VARCHAR(20)  NOT NULL DEFAULT '' COMMENT '审计类型: CONFIG_CHANGE/SYNC_BATCH/MANUAL_OP',
    `operator`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '操作人(system=同步任务)',
    `object_type` VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '对象类型: CONFIG/DATASET/DOCUMENT/SOURCE',
    `object_id`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '对象ID',
    `before_json` TEXT         COMMENT '变更前快照JSON',
    `after_json`  TEXT         COMMENT '变更后快照JSON',
    `batch_id`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '关联批次号(sync_record.id)',
    `remark`      VARCHAR(512) NOT NULL DEFAULT '' COMMENT '备注',
    `is_deleted`  TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_knowledge_audit_type_object` (`audit_type`, `object_id`),
    KEY `idx_knowledge_audit_batch` (`batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='知识生产线审计表(只插不改)';
