CREATE TABLE `ews_ai_api_key_config` (
    `id`           BIGINT       NOT NULL COMMENT '主键',
    `api_key`      VARCHAR(64)  NOT NULL DEFAULT '' COMMENT 'API密钥',
    `caller_id`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '调用方标识',
    `caller_name`  VARCHAR(100) NOT NULL DEFAULT '' COMMENT '调用方名称',
    `status`       TINYINT      NOT NULL DEFAULT 1  COMMENT '状态: 0-禁用 1-启用',
    `rate_limit`   INT          NOT NULL DEFAULT 20  COMMENT '限流QPS阈值',
    `ip_whitelist` VARCHAR(500) NOT NULL DEFAULT '' COMMENT 'IP白名单,逗号分隔',
    `is_deleted`   TINYINT      NOT NULL DEFAULT 0  COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_api_key_config_api_key` (`api_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='API密钥配置表';
