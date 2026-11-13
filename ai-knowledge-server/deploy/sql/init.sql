-- ==============================================
-- ai-knowledge-server DDL + 种子数据
-- 数据库: ews_ai_sync
-- ==============================================

-- 1. 知识库同步配置
CREATE TABLE IF NOT EXISTS `ews_ai_knowledge_config` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dataset_id` VARCHAR(64) DEFAULT NULL COMMENT 'Dify dataset_id',
    `dataset_name` VARCHAR(100) NOT NULL COMMENT '知识库名称（Dify dataset name）',
    `query_sql` TEXT NOT NULL COMMENT '数据源查询SQL',
    `source_id_field` VARCHAR(100) NOT NULL COMMENT '来源ID字段名',
    `source_title_field` VARCHAR(100) DEFAULT NULL COMMENT '来源标题字段名',
    `content_template` TEXT NOT NULL COMMENT '内容拼装模板',
    `enrich_config` TEXT DEFAULT NULL COMMENT '字段富化配置JSON',
    `group_field` VARCHAR(100) DEFAULT NULL COMMENT '分组字段名（SQL列名），为空则逐条模式',
    `group_template` TEXT DEFAULT NULL COMMENT '组内记录渲染模板',
    `group_max_records` INT DEFAULT 100 COMMENT '聚合文档单文档最大记录数',
    `chunk_mode` VARCHAR(20) DEFAULT 'automatic' COMMENT '分块模式 automatic/custom',
    `chunk_separator` VARCHAR(200) DEFAULT NULL COMMENT '分块分隔符',
    `chunk_max_tokens` INT DEFAULT NULL COMMENT '分块最大token数',
    `indexing_technique` VARCHAR(20) DEFAULT 'high_quality' COMMENT '索引方式 high_quality/economy',
    `retrieval_method` VARCHAR(20) DEFAULT 'semantic_search' COMMENT '检索模式 keyword_search/semantic_search/full_text_search/hybrid_search',
    `sync_enabled` TINYINT DEFAULT 0 COMMENT '是否启用同步 0-禁用 1-启用',
    `remark` VARCHAR(500) DEFAULT NULL COMMENT '备注',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_by` VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    `update_by` VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    `is_deleted` TINYINT DEFAULT 0 COMMENT '逻辑删除 0-正常 1-删除',
    PRIMARY KEY (`id`),
    KEY `idx_knowledge_config_dataset_name` (`dataset_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库同步配置';

-- 2. 知识库文档映射
CREATE TABLE IF NOT EXISTS `ews_ai_knowledge_document_mapping` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dataset_id` VARCHAR(64) NOT NULL COMMENT 'Dify dataset_id',
    `config_id` BIGINT NOT NULL COMMENT '关联配置ID',
    `source_id` VARCHAR(200) NOT NULL COMMENT '来源ID',
    `source_title` VARCHAR(500) DEFAULT NULL COMMENT '来源标题',
    `dify_document_id` VARCHAR(64) DEFAULT NULL COMMENT 'Dify document_id',
    `content_hash` VARCHAR(64) DEFAULT NULL COMMENT '内容MD5哈希',
    `content_text` MEDIUMTEXT DEFAULT NULL COMMENT '文档内容文本',
    `sync_status` VARCHAR(20) DEFAULT 'PENDING' COMMENT '同步状态 PENDING/SYNCED/FAILED/DELETED',
    `sync_mode` VARCHAR(20) DEFAULT 'PER_RECORD' COMMENT '同步模式 PER_RECORD逐条/AGGREGATED聚合',
    `last_sync_time` DATETIME DEFAULT NULL COMMENT '最近同步时间',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_by` VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    `update_by` VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    `is_deleted` TINYINT DEFAULT 0 COMMENT '逻辑删除 0-正常 1-删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_source` (`dataset_id`, `config_id`, `source_id`),
    KEY `idx_mapping_config_id` (`config_id`),
    KEY `idx_mapping_sync_status` (`sync_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库文档映射';

-- 3. 同步记录
CREATE TABLE IF NOT EXISTS `ews_ai_knowledge_sync_record` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `sync_date` DATE NOT NULL COMMENT '同步日期',
    `dataset_id` VARCHAR(64) NOT NULL COMMENT 'Dify dataset_id',
    `dataset_name` VARCHAR(100) NOT NULL COMMENT '知识库名称',
    `status` VARCHAR(20) DEFAULT 'RUNNING' COMMENT '同步状态 RUNNING/SUCCESS/FAILED',
    `total_count` INT DEFAULT 0 COMMENT '总数',
    `insert_count` INT DEFAULT 0 COMMENT '新增数',
    `update_count` INT DEFAULT 0 COMMENT '更新数',
    `skip_count` INT DEFAULT 0 COMMENT '跳过数',
    `delete_count` INT DEFAULT 0 COMMENT '删除数',
    `fail_count` INT DEFAULT 0 COMMENT '失败数',
    `cost_ms` BIGINT DEFAULT 0 COMMENT '耗时(ms)',
    `remark` VARCHAR(1000) DEFAULT NULL COMMENT '备注',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_by` VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    `update_by` VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    `is_deleted` TINYINT DEFAULT 0 COMMENT '逻辑删除 0-正常 1-删除',
    PRIMARY KEY (`id`),
    KEY `idx_sync_record_dataset_id` (`dataset_id`),
    KEY `idx_sync_record_date` (`sync_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='同步记录';

-- 4. 同步失败明细
CREATE TABLE IF NOT EXISTS `ews_ai_sync_fail_detail` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `record_id` BIGINT NOT NULL COMMENT '关联同步记录ID',
    `source_id` VARCHAR(200) DEFAULT NULL COMMENT '来源ID',
    `source_title` VARCHAR(500) DEFAULT NULL COMMENT '来源标题',
    `fail_reason` VARCHAR(2000) DEFAULT NULL COMMENT '失败原因',
    `status` VARCHAR(20) DEFAULT 'PENDING' COMMENT '状态 PENDING/RETRIED/IGNORED',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_by` VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    `update_by` VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    `is_deleted` TINYINT DEFAULT 0 COMMENT '逻辑删除 0-正常 1-删除',
    PRIMARY KEY (`id`),
    KEY `idx_fail_record_id` (`record_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='同步失败明细';

-- ==============================================
-- 种子数据（6条知识库配置）
-- ==============================================

-- 22. 系统自建勿删-促销活动
INSERT INTO `ews_ai_knowledge_config` (`id`, `dataset_name`, `query_sql`, `source_id_field`, `source_title_field`, `content_template`, `enrich_config`, `group_field`, `group_template`, `group_max_records`, `chunk_mode`, `chunk_separator`, `chunk_max_tokens`, `indexing_technique`, `retrieval_method`, `sync_enabled`, `remark`) VALUES
(22, '系统自建勿删-促销活动', 'SELECT p.PROMOTION_ID, p.PROMOTION_NAME,
  MIN(p.START_TIME) AS START_TIME,
  MAX(p.END_TIME) AS END_TIME,
  CASE WHEN SUM(CASE WHEN p.SUSPENDED = ''1'' THEN 1 ELSE 0 END) = COUNT(*) THEN ''已暂停''
       WHEN NOW() < MIN(p.START_TIME) THEN ''未开始''
       WHEN NOW() > MAX(p.END_TIME) THEN ''已结束''
       ELSE ''进行中'' END AS STATUS_DESC,
  GROUP_CONCAT(DISTINCT p.ITEM_IDS ORDER BY p.ITEM_IDS SEPARATOR '','') AS ITEM_IDS,
  GROUP_CONCAT(DISTINCT p.STORE_CODES ORDER BY p.STORE_CODES SEPARATOR '','') AS STORE_CODES,
  (SELECT GROUP_CONCAT(tag.CUSTOM_NAME SEPARATOR '','') FROM ods_dm_promotion_tag tag WHERE tag.PROMOTION_ID = p.PROMOTION_ID AND tag.DELETE_MARK != ''1'' AND tag.CUSTOM_NAME IS NOT NULL AND tag.CUSTOM_NAME != '''') AS TAG_NAME
FROM ods_dm_promotion p
WHERE p.DELETE_MARK = ''0''
GROUP BY p.PROMOTION_ID, p.PROMOTION_NAME', 'PROMOTION_ID', 'PROMOTION_NAME', '促销名称: {PROMOTION_NAME}
开始时间: {START_TIME}
结束时间: {END_TIME}
状态: {STATUS_DESC}
标签: {TAG_NAME}
包含商品:
{ITEM_NAMES}
覆盖门店:
{STORE_NAMES}', '[{"srcField": "ITEM_IDS", "table": "ads_product_v", "keyCol": "ITEM_IDNT", "valCol": "ITEM_DESC", "alias": "ITEM_NAMES"}, {"srcField": "STORE_CODES", "table": "dim_organization", 
  "keyCol": "LOC_IDNT", "valCol": "LOC_DESC", "alias": "STORE_NAMES", "includeKey": true}]', NULL, NULL, 200, 'automatic', NULL, 1500, 'high_quality', 'semantic_search', 1, 'C方案-商品门店名称按行+enrich富化+门店带ID+automatic分块');

-- 38. 系统自建勿删-促销标签
INSERT INTO `ews_ai_knowledge_config` (`id`, `dataset_name`, `query_sql`, `source_id_field`, `source_title_field`, `content_template`, `enrich_config`, `group_field`, `group_template`, `group_max_records`, `chunk_mode`, `chunk_separator`, `chunk_max_tokens`, `indexing_technique`, `retrieval_method`, `sync_enabled`, `remark`) VALUES
(38, '系统自建勿删-促销标签', 'SELECT ID, PROMOTION_ID, PROMOTION_NAME, CUSTOM_NAME, START_TIME, END_TIME, PROMOTION_ID_STR FROM ods_dm_promotion_tag WHERE END_TIME > NOW() AND ACTIVITY_STATUS = ''1''', 'ID', 'PROMOTION_NAME', 'ID: {ID}
promotion_id: {PROMOTION_ID}
promotion_name: {PROMOTION_NAME}
custom_name: {CUSTOM_NAME}
start_time: {START_TIME}
end_time: {END_TIME}
promotion_id_str: {PROMOTION_ID_STR}', NULL, NULL, NULL, 100, 'automatic', NULL, 800, 'high_quality', 'semantic_search', 1, NULL);

-- 39. 系统自建勿删-正装商品详情
INSERT INTO `ews_ai_knowledge_config` (`id`, `dataset_name`, `query_sql`, `source_id_field`, `source_title_field`, `content_template`, `enrich_config`, `group_field`, `group_template`, `group_max_records`, `chunk_mode`, `chunk_separator`, `chunk_max_tokens`, `indexing_technique`, `retrieval_method`, `sync_enabled`, `remark`) VALUES
(39, '系统自建勿删-正装商品详情', 'SELECT IFNULL(SPU_NAME_CN, ITEM_DESC) AS SKU_NAME, ITEM_IDNT AS ITEM_CODE, BRAND_NAME, BRAND_EN, ALIAS, ABBREVIATION, CONCAT_WS(''_'', NULLIF(CB_LEVEL1_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL2_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL3_CATEGORY_NAME, '''')) AS CATEGORY_INFO, SPECS, SHELF_LIFE, EFFECT_NAME, TAG_NAME, SOCIAL_CLAIM, INTRO, COMPOSITION_NAME, APPLICABLE_POPULATION, APPLICABLE_AGE, APPLICABLE_SEASON, APPLICABLE_SEX, SKIN_TYPE, TIME_TO_MARKET, MADE_IN, LAST_30D_SALES_QTY_PERC, ''正装'' AS PACKAGE_TYPE FROM ads_product_v WHERE MS_STATUS = 1 AND ITEM_DESC IS NOT NULL AND PACKAGE_SPEC = 0', 'ITEM_CODE', 'SKU_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', NULL, 'BRAND_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', 100, 'custom', '
###', 500, 'high_quality', 'semantic_search', 1, NULL);

-- 40. 系统自建勿删-小样商品详情
INSERT INTO `ews_ai_knowledge_config` (`id`, `dataset_name`, `query_sql`, `source_id_field`, `source_title_field`, `content_template`, `enrich_config`, `group_field`, `group_template`, `group_max_records`, `chunk_mode`, `chunk_separator`, `chunk_max_tokens`, `indexing_technique`, `retrieval_method`, `sync_enabled`, `remark`) VALUES
(40, '系统自建勿删-小样商品详情', 'SELECT IFNULL(SPU_NAME_CN, ITEM_DESC) AS SKU_NAME, ITEM_IDNT AS ITEM_CODE, BRAND_NAME, BRAND_EN, ALIAS, ABBREVIATION, CONCAT_WS(''_'', NULLIF(CB_LEVEL1_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL2_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL3_CATEGORY_NAME, '''')) AS CATEGORY_INFO, SPECS, SHELF_LIFE, EFFECT_NAME, TAG_NAME, SOCIAL_CLAIM, INTRO, COMPOSITION_NAME, APPLICABLE_POPULATION, APPLICABLE_AGE, APPLICABLE_SEASON, APPLICABLE_SEX, SKIN_TYPE, TIME_TO_MARKET, MADE_IN, LAST_30D_SALES_QTY_PERC, ''小样'' AS PACKAGE_TYPE FROM ads_product_v WHERE MS_STATUS = 1 AND ITEM_DESC IS NOT NULL AND PACKAGE_SPEC = 1', 'ITEM_CODE', 'SKU_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', NULL, 'BRAND_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', 100, 'custom', '
###', 500, 'high_quality', 'semantic_search', 1, NULL);

-- 49. 系统自建勿删-正装商品详情-全文
INSERT INTO `ews_ai_knowledge_config` (`id`, `dataset_name`, `query_sql`, `source_id_field`, `source_title_field`, `content_template`, `enrich_config`, `group_field`, `group_template`, `group_max_records`, `chunk_mode`, `chunk_separator`, `chunk_max_tokens`, `indexing_technique`, `retrieval_method`, `sync_enabled`, `remark`) VALUES
(49, '系统自建勿删-正装商品详情-全文', 'SELECT IFNULL(SPU_NAME_CN, ITEM_DESC) AS SKU_NAME, ITEM_IDNT AS ITEM_CODE, BRAND_NAME, BRAND_EN, ALIAS, ABBREVIATION, CONCAT_WS(''_'', NULLIF(CB_LEVEL1_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL2_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL3_CATEGORY_NAME, '''')) AS CATEGORY_INFO, SPECS, SHELF_LIFE, EFFECT_NAME, TAG_NAME, SOCIAL_CLAIM, INTRO, COMPOSITION_NAME, APPLICABLE_POPULATION, APPLICABLE_AGE, APPLICABLE_SEASON, APPLICABLE_SEX, SKIN_TYPE, TIME_TO_MARKET, MADE_IN, LAST_30D_SALES_QTY_PERC, ''正装'' AS PACKAGE_TYPE FROM ads_product_v WHERE MS_STATUS = 1 AND ITEM_DESC IS NOT NULL AND PACKAGE_SPEC = 0', 'ITEM_CODE', 'SKU_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', NULL, 'BRAND_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', 100, 'custom', '
###', 500, 'high_quality', 'full_text_search', 1, NULL);

-- 50. 系统自建勿删-小样商品详情-全文
INSERT INTO `ews_ai_knowledge_config` (`id`, `dataset_name`, `query_sql`, `source_id_field`, `source_title_field`, `content_template`, `enrich_config`, `group_field`, `group_template`, `group_max_records`, `chunk_mode`, `chunk_separator`, `chunk_max_tokens`, `indexing_technique`, `retrieval_method`, `sync_enabled`, `remark`) VALUES
(50, '系统自建勿删-小样商品详情-全文', 'SELECT IFNULL(SPU_NAME_CN, ITEM_DESC) AS SKU_NAME, ITEM_IDNT AS ITEM_CODE, BRAND_NAME, BRAND_EN, ALIAS, ABBREVIATION, CONCAT_WS(''_'', NULLIF(CB_LEVEL1_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL2_CATEGORY_NAME, ''''), NULLIF(CB_LEVEL3_CATEGORY_NAME, '''')) AS CATEGORY_INFO, SPECS, SHELF_LIFE, EFFECT_NAME, TAG_NAME, SOCIAL_CLAIM, INTRO, COMPOSITION_NAME, APPLICABLE_POPULATION, APPLICABLE_AGE, APPLICABLE_SEASON, APPLICABLE_SEX, SKIN_TYPE, TIME_TO_MARKET, MADE_IN, LAST_30D_SALES_QTY_PERC, ''小样'' AS PACKAGE_TYPE FROM ads_product_v WHERE MS_STATUS = 1 AND ITEM_DESC IS NOT NULL AND PACKAGE_SPEC = 1', 'ITEM_CODE', 'SKU_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', NULL, 'BRAND_NAME', '商品名: {SKU_NAME}
分类: {CATEGORY_INFO}
品牌名: {BRAND_NAME}
功效: {EFFECT_NAME}
广告语: {SOCIAL_CLAIM}
描述: {INTRO}
标签: {TAG_NAME}
销量: {LAST_30D_SALES_QTY_PERC}
适用人群: {APPLICABLE_POPULATION}
适用年龄: {APPLICABLE_AGE}
适用季节: {APPLICABLE_SEASON}
适用性别: {APPLICABLE_SEX}
肤质: {SKIN_TYPE}
上市时间: {TIME_TO_MARKET}
产地: {MADE_IN}
保质期: {SHELF_LIFE}
规格: {SPECS}
成分: {COMPOSITION_NAME}
包装类型: {PACKAGE_TYPE}
商品编码: {ITEM_CODE}
品牌英文名: {BRAND_EN}
别名: {ALIAS}
简称: {ABBREVIATION}', 100, 'custom', '
###', 500, 'high_quality', 'full_text_search', 1, NULL);
