-- =====================================================================
-- ai-guide-server 初始化 DDL + 种子数据
-- 库：ews_ai_sync（UAT: ai_uat_db / PROD: ai_sync_db）
-- 规范：全字段 NOT NULL + DEFAULT、每字段 COMMENT、索引 ≤5、软删 is_deleted
-- =====================================================================

-- 1. 事实审计表（R4：事实可溯源覆盖率 100%）
CREATE TABLE IF NOT EXISTS `ews_ai_message_fact` (
    `id`              BIGINT        NOT NULL COMMENT '主键(雪花)',
    `message_id`      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '企微消息ID(幂等键)',
    `session_id`      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '会话ID',
    `user_id`         VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '终端用户ID',
    `store_code`      VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '门店号',
    `trace_id`        VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '链路追踪ID',
    `source_id`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '事实主体ID(SKU/活动)',
    `source_type`     VARCHAR(16)   NOT NULL DEFAULT '' COMMENT '主体类型: SKU/ACTIVITY/FAQ',
    `grade`           VARCHAR(2)    NOT NULL DEFAULT 'C' COMMENT '请求分级: A/B/C',
    `fact_fields`     VARCHAR(4096) NOT NULL DEFAULT '' COMMENT '核验事实JSON(字段名/值)',
    `fact_status`     VARCHAR(16)   NOT NULL DEFAULT '' COMMENT '核验状态: OK/PARTIAL/UNKNOWN',
    `snapshot_at`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '事实快照时刻',
    `excluded`        TINYINT       NOT NULL DEFAULT 0 COMMENT '是否被剔除: 0-否 1-是',
    `exclude_reason`  VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '剔除原因: OFF_SHELF/NOT_IN_STORE/ACTIVITY_ENDED/NOT_FOUND/VERIFY_TIMEOUT',
    `answer_quoted`   TINYINT       NOT NULL DEFAULT 0 COMMENT '答案是否引用: 0-否 1-是',
    `verify_cost_ms`  INT           NOT NULL DEFAULT 0 COMMENT '核验耗时(ms)',
    `verify_batch_id` VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '核验批次ID',
    `degrade_level`   VARCHAR(4)    NOT NULL DEFAULT 'L0' COMMENT '降级级别: L0~L5',
    `is_deleted`      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_message_fact_message_id` (`message_id`),
    KEY `idx_message_fact_session_id` (`session_id`),
    KEY `idx_message_fact_source_id` (`source_id`),
    KEY `idx_message_fact_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI导购消息事实审计表';

-- 2. 会话状态表
CREATE TABLE IF NOT EXISTS `ews_ai_chat_session` (
    `id`              BIGINT        NOT NULL COMMENT '主键(雪花)',
    `session_id`      VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '会话ID',
    `user_id`         VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '终端用户ID',
    `store_code`      VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '门店号',
    `channel`         VARCHAR(16)   NOT NULL DEFAULT 'WECOM' COMMENT '渠道: WECOM',
    `turn_count`      INT           NOT NULL DEFAULT 0 COMMENT '对话轮数',
    `last_intent`     VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '最近意图编码',
    `last_slots`      VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '最近槽位JSON(品类/功效/价格带/人群)',
    `last_refer_ids`  VARCHAR(512)  NOT NULL DEFAULT '' COMMENT '最近引用商品ID列表JSON(复述必核验)',
    `last_reply_type` VARCHAR(16)   NOT NULL DEFAULT '' COMMENT '最近回复类型: TEXT/FACT_CARD/HANDOFF_CARD',
    `last_message_id` VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '最近消息ID',
    `status`          TINYINT       NOT NULL DEFAULT 1 COMMENT '状态: 0-关闭 1-进行中',
    `is_deleted`      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_chat_session_session_id` (`session_id`),
    KEY `idx_chat_session_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='AI导购会话状态表';

-- 3. 意图配置表（12类起步，运营自助扩展）
CREATE TABLE IF NOT EXISTS `ews_ai_intent_config` (
    `id`              BIGINT        NOT NULL COMMENT '主键(雪花)',
    `intent_code`     VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '意图编码: GREETING/PRICE_CONSULT等',
    `intent_name`     VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '意图名称',
    `keywords`        VARCHAR(2048) NOT NULL DEFAULT '' COMMENT '命中词典(分号分隔)',
    `priority`        INT           NOT NULL DEFAULT 0 COMMENT '匹配优先级,大者优先',
    `default_grade`   VARCHAR(2)    NOT NULL DEFAULT 'B' COMMENT '默认分级: A/B/C',
    `search_required` TINYINT       NOT NULL DEFAULT 0 COMMENT '是否需检索: 0-否 1-是',
    `verify_required` TINYINT       NOT NULL DEFAULT 0 COMMENT '是否需核验: 0-否 1-是',
    `enabled`         TINYINT       NOT NULL DEFAULT 1 COMMENT '启用: 0-禁用 1-启用',
    `remark`          VARCHAR(255)  NOT NULL DEFAULT '' COMMENT '备注',
    `is_deleted`      TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_intent_config_intent_code` (`intent_code`),
    KEY `idx_intent_config_enabled` (`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='意图分类配置表';

-- 4. 分级路由规则表（热生效，first-match-wins）
CREATE TABLE IF NOT EXISTS `ews_ai_route_rule` (
    `id`           BIGINT       NOT NULL COMMENT '主键(雪花)',
    `rule_name`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '规则名称',
    `match_type`   VARCHAR(16)  NOT NULL DEFAULT 'KEYWORD' COMMENT '匹配类型: INTENT/SLOT/KEYWORD',
    `match_value`  VARCHAR(512) NOT NULL DEFAULT '' COMMENT '匹配值(意图编码/槽位条件/正则关键词)',
    `target_grade` VARCHAR(2)   NOT NULL DEFAULT 'C' COMMENT '目标分级: A/B/C',
    `priority`     INT          NOT NULL DEFAULT 0 COMMENT '优先级,大者优先,先命中先生效',
    `enabled`      TINYINT       NOT NULL DEFAULT 1 COMMENT '启用: 0-禁用 1-启用',
    `remark`       VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    `is_deleted`   TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`    VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_route_rule_enabled_priority` (`enabled`, `priority`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='请求分级路由规则表';

-- 5. FAQ 缓存表（A 类直答，不走 LLM）
CREATE TABLE IF NOT EXISTS `ews_ai_faq_cache` (
    `id`                  BIGINT        NOT NULL COMMENT '主键(雪花)',
    `question`            VARCHAR(512)  NOT NULL DEFAULT '' COMMENT '标准问题',
    `normalized_question` VARCHAR(512)  NOT NULL DEFAULT '' COMMENT '归一化问题(去标点/空白/全半角)',
    `question_hash`       VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '问题哈希(md5(归一化问题|门店号))',
    `answer`              VARCHAR(2048) NOT NULL DEFAULT '' COMMENT '标准答案(模板直出,不走LLM)',
    `intent_code`         VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '关联意图编码',
    `store_code`          VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '门店号,空为全门店通用',
    `hit_count`           INT           NOT NULL DEFAULT 0 COMMENT '累计命中次数',
    `last_hit_time`       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近命中时间',
    `enabled`             TINYINT       NOT NULL DEFAULT 1 COMMENT '启用: 0-禁用 1-启用',
    `is_deleted`          TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`           VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`           VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_faq_cache_question_hash` (`question_hash`),
    KEY `idx_faq_cache_enabled` (`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='FAQ缓存表(A类直答)';

-- 6. 降级话术模板表（含锁定段）
CREATE TABLE IF NOT EXISTS `ews_ai_degrade_template` (
    `id`            BIGINT        NOT NULL COMMENT '主键(雪花)',
    `template_code` VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '模板编码',
    `template_name` VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '模板名称',
    `scene`         VARCHAR(32)   NOT NULL DEFAULT '' COMMENT '使用场景: L1_GENERATE/L2_VERIFY/L3_BREAKER/L4_RETRIEVE/FACT_CARD/HANDOFF/DISCLAIMER/SENSITIVE_REFUSE',
    `content`       VARCHAR(4096) NOT NULL DEFAULT '' COMMENT '模板内容,支持${title}/${price}等占位符',
    `locked`        TINYINT       NOT NULL DEFAULT 0 COMMENT '是否锁定段: 0-否 1-是(answer_ground等锁定内容,运营不可删改)',
    `enabled`       TINYINT       NOT NULL DEFAULT 1 COMMENT '启用: 0-禁用 1-启用',
    `remark`        VARCHAR(255)  NOT NULL DEFAULT '' COMMENT '备注',
    `is_deleted`    TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`     VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`     VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_degrade_template_template_code` (`template_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='降级话术模板表';

-- =====================================================================
-- 种子数据：12 类意图
-- =====================================================================
INSERT INTO `ews_ai_intent_config` (`id`, `intent_code`, `intent_name`, `keywords`, `priority`, `default_grade`, `search_required`, `verify_required`, `enabled`, `remark`, `create_by`) VALUES
(1001, 'GREETING', '问候寒暄', '你好;您好;hi;hello;在吗;早上好;下午好;晚上好', 100, 'A', 0, 0, 1, '寒暄欢迎', 'seed'),
(1002, 'CHAT_CHITCHAT', '闲聊', '你是谁;你是机器人吗;谢谢;辛苦了', 90, 'A', 0, 0, 1, '闲聊兜底', 'seed'),
(1003, 'STORE_CONSULT', '门店信息咨询', '门店地址;几点开门;营业时间;怎么走;停车', 80, 'A', 0, 0, 1, '门店基础信息', 'seed'),
(1004, 'AFTER_SALES', '售后会员咨询', '退货;退款;换货;售后;保修;会员积分;会员卡', 70, 'A', 0, 0, 1, '售后政策', 'seed'),
(1005, 'COMPLAINT_TRANSFER', '投诉转人工', '投诉;人工;转人工;找店长;差评', 110, 'A', 0, 0, 1, '投诉必转人工', 'seed'),
(1006, 'PRODUCT_RECOMMEND', '商品推荐', '推荐;介绍一款;有什么;买什么;哪个好;求推荐', 60, 'B', 1, 0, 1, '商品推荐', 'seed'),
(1007, 'PRODUCT_CONSULT', '商品咨询', '这款;那个;适合;有什么区别;成分怎么样', 50, 'B', 1, 0, 1, '点名/指代商品咨询', 'seed'),
(1008, 'USAGE_CONSULT', '功效用法咨询', '怎么用;用法;功效;适合什么肤质;多久见效;可以用吗', 55, 'B', 1, 0, 1, '功效用法', 'seed'),
(1009, 'PRICE_CONSULT', '价格咨询', '多少钱;价格;贵不贵;打折吗;优惠价;几折', 120, 'C', 1, 1, 1, '价格动态事实', 'seed'),
(1010, 'STOCK_CONSULT', '库存到货咨询', '有货吗;有现货吗;还有吗;缺货吗;什么时候到货;断货', 120, 'C', 1, 1, 1, '库存动态事实', 'seed'),
(1011, 'ACTIVITY_CONSULT', '活动优惠咨询', '活动;满减;买赠;优惠券;秒杀;折扣;优惠到什么时候', 120, 'C', 1, 1, 1, '活动动态事实', 'seed'),
(1012, 'AVAILABILITY_CONSULT', '上下架门店可售咨询', '下架了吗;还能买吗;本店有吗;店里卖吗;上架', 120, 'C', 1, 1, 1, '上下架/门店可售动态事实', 'seed');

-- =====================================================================
-- 种子数据：分级路由规则（first-match-wins，priority 降序）
-- =====================================================================
INSERT INTO `ews_ai_route_rule` (`id`, `rule_name`, `match_type`, `match_value`, `target_grade`, `priority`, `enabled`, `remark`, `create_by`) VALUES
(2001, '点名SKU必核验', 'SLOT', 'mentionedSkuIds', 'C', 1000, 1, '导购点名SKU即使检索未召回也必须核验(R4)', 'seed'),
(2002, '动态事实关键词', 'KEYWORD', '多少钱|有货|现货|还有吗|下架|过期|截止|几折|满减|券', 'C', 900, 1, '动态事实意图关键词直达C类', 'seed'),
(2003, '活动意图', 'INTENT', 'ACTIVITY_CONSULT', 'C', 800, 1, '活动咨询默认C类', 'seed'),
(2004, '价格意图', 'INTENT', 'PRICE_CONSULT', 'C', 800, 1, '价格咨询默认C类', 'seed'),
(2005, '库存意图', 'INTENT', 'STOCK_CONSULT', 'C', 800, 1, '库存咨询默认C类', 'seed'),
(2006, '上下架意图', 'INTENT', 'AVAILABILITY_CONSULT', 'C', 800, 1, '上下架咨询默认C类', 'seed'),
(2007, '推荐意图', 'INTENT', 'PRODUCT_RECOMMEND', 'B', 700, 1, '商品推荐默认B类', 'seed'),
(2008, '商品咨询意图', 'INTENT', 'PRODUCT_CONSULT', 'B', 700, 1, '商品咨询默认B类', 'seed'),
(2009, '功效意图', 'INTENT', 'USAGE_CONSULT', 'B', 700, 1, '功效用法默认B类', 'seed'),
(2010, '寒暄直答', 'INTENT', 'GREETING', 'A', 600, 1, '寒暄FAQ直答', 'seed'),
(2011, '投诉转人工', 'INTENT', 'COMPLAINT_TRANSFER', 'A', 850, 1, '投诉类直出转人工', 'seed');

-- =====================================================================
-- 种子数据：降级话术模板（8 场景）
-- =====================================================================
INSERT INTO `ews_ai_degrade_template` (`id`, `template_code`, `template_name`, `scene`, `content`, `locked`, `enabled`, `remark`, `create_by`) VALUES
(3001, 'TPL_L1_GENERATE', '生成降级模板', 'L1_GENERATE', '为您整理如下：\n${answer_ground}\n具体以门店现场为准哦', 0, 1, 'Dify超时/异常时facts直接渲染', 'seed'),
(3002, 'TPL_L2_VERIFY', '核验降级模板', 'L2_VERIFY', '为您找到相关商品：${titles}\n部分信息正在确认中，可到店咨询详情哦', 0, 1, '核验部分失败时少说', 'seed'),
(3003, 'TPL_L3_BREAKER', '核验熔断模板', 'L3_BREAKER', '抱歉，商品信息暂时无法确认，已为您转接门店导购，请稍候~', 0, 1, '核验下游不可用时C类转交接', 'seed'),
(3004, 'TPL_L4_RETRIEVE', '检索降级模板', 'L4_RETRIEVE', '这个问题我暂时答不好，您可以试试问我们店的热门活动哦~', 0, 1, '检索栈异常时FAQ兜底', 'seed'),
(3005, 'TPL_FACT_CARD', '事实卡片模板', 'FACT_CARD', '为您查到：\n${fact_lines}\n以上信息核实于 ${snapshot_time}', 0, 1, '治理失败/核验降级时事实直出', 'seed'),
(3006, 'TPL_HANDOFF', '交接卡片模板', 'HANDOFF', '暂时没有找到合适的商品，已为您转接专属导购，会尽快回复您~', 0, 1, '存活=0时转交接,禁止自由发挥', 'seed'),
(3007, 'TPL_DISCLAIMER', '免责声明', 'DISCLAIMER', '（价格与库存以门店实时为准）', 1, 1, '锁定段：facts注入必附,运营不可删改', 'seed'),
(3008, 'TPL_SENSITIVE_REFUSE', '敏感拒答模板', 'SENSITIVE_REFUSE', '抱歉，这个问题不太适合由我来回答呢，有商品选购问题随时找我~', 0, 1, '敏感词命中拒答', 'seed');

-- =====================================================================
-- 种子数据：示例 FAQ（A 类直答）
-- =====================================================================
INSERT INTO `ews_ai_faq_cache` (`id`, `question`, `normalized_question`, `question_hash`, `answer`, `intent_code`, `store_code`, `enabled`, `create_by`) VALUES
(4001, '你好', '你好', MD5(CONCAT('你好|')), '您好呀~ 我是AI导购小助手，保湿、美白、防晒都可以问我哦，请问有什么可以帮您？', 'GREETING', '', 1, 'seed'),
(4002, '你们几点开门', '你们几点开门', MD5(CONCAT('你们几点开门|')), '我们门店营业时间为早10点到晚10点，节假日照常营业，欢迎光临~', 'STORE_CONSULT', '', 1, 'seed'),
(4003, '可以退货吗', '可以退货吗', MD5(CONCAT('可以退货吗|')), '支持7天无理由退货（未拆封），拆封后质量问题也可退换，具体可到店咨询售后台哦', 'AFTER_SALES', '', 1, 'seed');

-- 7. 敏感词配置表（运营自助，热生效）
CREATE TABLE IF NOT EXISTS `ews_ai_sensitive_word` (
    `id`          BIGINT       NOT NULL COMMENT '主键(雪花)',
    `word`        VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '敏感词',
    `category`    VARCHAR(32)  NOT NULL DEFAULT 'POLITICS' COMMENT '词类: POLITICS/PORN/VIOLENCE/GAMBLING/CUSTOM',
    `enabled`     TINYINT      NOT NULL DEFAULT 1 COMMENT '启用: 0-禁用 1-启用',
    `remark`      VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    `is_deleted`  TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0-正常 1-删除',
    `create_by`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '创建人',
    `update_by`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '更新人',
    `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sensitive_word_word` (`word`),
    KEY `idx_sensitive_word_enabled` (`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='敏感词配置表';

INSERT INTO `ews_ai_sensitive_word` (`id`, `word`, `category`, `enabled`, `remark`, `create_by`) VALUES
(5001, '裸', 'PORN', 1, '样例词', 'seed'),
(5002, '赌', 'GAMBLING', 1, '样例词', 'seed'),
(5003, '毒品', 'CUSTOM', 1, '样例词', 'seed'),
(5004, '代购发票', 'CUSTOM', 1, '样例词', 'seed');

-- 7. 问答链路日志（线上采集数据源；trace_id 唯一保证降级直写与 MQ 消费幂等）
CREATE TABLE IF NOT EXISTS ews_ai_trace_log (
  id BIGINT NOT NULL COMMENT '主键(雪花)',
  trace_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '链路ID(messageId)',
  question VARCHAR(500) NOT NULL DEFAULT '' COMMENT '用户问题',
  answer TEXT COMMENT '回答',
  grade VARCHAR(2) NOT NULL DEFAULT '' COMMENT '请求分级',
  intent VARCHAR(32) NOT NULL DEFAULT '' COMMENT '意图',
  degrade_level VARCHAR(4) NOT NULL DEFAULT 'L0' COMMENT '降级级别',
  latency_ms INT NOT NULL DEFAULT 0 COMMENT '端到端耗时(ms)',
  session_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '会话ID',
  turn_count INT NOT NULL DEFAULT 1 COMMENT '会话轮数',
  store_code VARCHAR(32) NOT NULL DEFAULT '' COMMENT '门店号',
  source VARCHAR(16) NOT NULL DEFAULT 'app' COMMENT '流量来源: app=线上 eval=评测',
  metadata VARCHAR(2048) NOT NULL DEFAULT '' COMMENT '元数据JSON(user_id/facts数/stages摘要)',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_trace_log_trace_id (trace_id),
  KEY idx_trace_log_create_time (create_time),
  KEY idx_trace_log_session (session_id),
  KEY idx_trace_log_degrade (degrade_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='问答链路日志(线上采集数据源)';

-- =====================================================================
-- 评测体系表（Langfuse 改造 T0；业务库为评测集主数据，Langfuse 为同步投影）
-- =====================================================================
CREATE TABLE IF NOT EXISTS `ews_ai_eval_case` (
  `id` bigint NOT NULL COMMENT '主键(雪花)',
  `case_no` varchar(32) NOT NULL DEFAULT '' COMMENT '用例编号(同步幂等键,=Langfuse metadata.sid)',
  `question` varchar(500) NOT NULL DEFAULT '' COMMENT '用户问题',
  `expected_intent` varchar(32) NOT NULL DEFAULT '' COMMENT '期望意图编码',
  `expected_source_ids` varchar(512) NOT NULL DEFAULT '' COMMENT '期望命中的商品/活动ID(CSV,可空)',
  `expected_keywords` varchar(512) NOT NULL DEFAULT '' COMMENT '答案应包含的关键词(CSV,可空)',
  `expected_output` varchar(1000) NOT NULL DEFAULT '' COMMENT '要点式参考答案(judge评测用,可空)',
  `metadata` varchar(2000) NOT NULL DEFAULT '' COMMENT '元数据JSON(expectedGrade/expectedBehavior/turnScript/judgeCriteria/source/difficulty等)',
  `store_code` varchar(32) NOT NULL DEFAULT '' COMMENT '门店号',
  `category` varchar(32) NOT NULL DEFAULT '' COMMENT '用例分类: intent/retrieval/e2e/online',
  `enabled` tinyint NOT NULL DEFAULT '1' COMMENT '启用: 0-禁用 1-启用',
  `langfuse_item_id` varchar(64) DEFAULT NULL COMMENT 'Langfuse DatasetItem ID(同步器回写)',
  `langfuse_synced_at` datetime DEFAULT NULL COMMENT '最近同步至Langfuse时间',
  `remark` varchar(255) NOT NULL DEFAULT '' COMMENT '备注',
  `is_deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `create_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_eval_case_no` (`case_no`),
  KEY `idx_eval_case_category` (`category`,`enabled`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='评测用例表(评测集主数据)';

CREATE TABLE IF NOT EXISTS `ews_ai_eval_result` (
  `id` bigint NOT NULL COMMENT '主键(雪花)',
  `batch_id` varchar(32) NOT NULL DEFAULT '' COMMENT '评测批次ID',
  `case_id` bigint NOT NULL DEFAULT '0' COMMENT '用例ID',
  `dataset_run_id` varchar(64) NOT NULL DEFAULT '' COMMENT 'Langfuse Dataset Run ID',
  `question` varchar(500) NOT NULL DEFAULT '' COMMENT '用户问题',
  `actual_intent` varchar(32) NOT NULL DEFAULT '' COMMENT '实际意图',
  `intent_hit` tinyint NOT NULL DEFAULT '0' COMMENT '意图命中: 0-否 1-是',
  `recall_hit` tinyint NOT NULL DEFAULT '0' COMMENT '检索命中: 0-否 1-是',
  `keyword_hit` tinyint NOT NULL DEFAULT '0' COMMENT '关键词命中: 0-否 1-是',
  `degrade_level` varchar(4) NOT NULL DEFAULT 'L0' COMMENT '降级级别',
  `cost_ms` int NOT NULL DEFAULT '0' COMMENT '耗时(ms)',
  `reply` text COMMENT '实际回复',
  `is_deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `create_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_eval_result_batch` (`batch_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='评测结果表(审计快照)';

CREATE TABLE IF NOT EXISTS `ews_ai_eval_candidate` (
  `id` bigint NOT NULL COMMENT '主键(雪花)',
  `trace_id` varchar(64) NOT NULL DEFAULT '' COMMENT '链路ID(messageId)',
  `question` varchar(500) NOT NULL DEFAULT '' COMMENT '用户问题',
  `answer` text COMMENT '实际回答',
  `session_id` varchar(64) NOT NULL DEFAULT '' COMMENT '会话ID',
  `grade` varchar(2) NOT NULL DEFAULT '' COMMENT '请求分级',
  `intent` varchar(32) NOT NULL DEFAULT '' COMMENT '意图',
  `degrade_level` varchar(4) NOT NULL DEFAULT 'L0' COMMENT '降级级别',
  `latency_ms` int NOT NULL DEFAULT '0' COMMENT '端到端耗时(ms)',
  `turn_count` int NOT NULL DEFAULT '1' COMMENT '会话轮数',
  `sample_reason` varchar(32) NOT NULL DEFAULT '' COMMENT '采样原因: RANDOM/DEGRADED/SLOW/MULTI_TURN/NEGATIVE_FEEDBACK',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态: PENDING/ADOPTED/REJECTED',
  `eval_case_id` bigint NOT NULL DEFAULT '0' COMMENT '采纳后生成的用例ID',
  `collected_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '采集时间',
  `is_deleted` tinyint NOT NULL DEFAULT '0' COMMENT '逻辑删除',
  `create_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `update_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_eval_candidate_trace` (`trace_id`),
  KEY `idx_eval_candidate_status` (`status`,`collected_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='评测候选池(线上采集待标注)';

CREATE TABLE IF NOT EXISTS `ews_ai_feedback` (
  `id` bigint NOT NULL COMMENT '主键(雪花)',
  `trace_id` varchar(64) NOT NULL DEFAULT '' COMMENT '关联 ews_ai_trace_log.trace_id',
  `session_id` varchar(64) NOT NULL DEFAULT '' COMMENT '会话ID',
  `user_id` varchar(64) NOT NULL DEFAULT '' COMMENT '用户ID',
  `store_code` varchar(32) NOT NULL DEFAULT '' COMMENT '门店号',
  `rating` tinyint NOT NULL DEFAULT '1' COMMENT '反馈: 1=差评 -1=赞',
  `reason` varchar(255) NOT NULL DEFAULT '' COMMENT '原因标签',
  `comment` varchar(500) NOT NULL DEFAULT '' COMMENT '用户补充说明',
  `judge_score` tinyint DEFAULT NULL COMMENT 'judge复核结论 1=确认差 0=误判 NULL=未复核',
  `create_by` varchar(64) NOT NULL DEFAULT '' COMMENT '创建人',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_feedback_trace` (`trace_id`),
  KEY `idx_feedback_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='用户反馈(企微侧边栏上报)';
