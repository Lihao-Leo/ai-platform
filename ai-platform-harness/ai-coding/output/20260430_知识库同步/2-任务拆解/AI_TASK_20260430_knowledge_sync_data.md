# 知识库同步数据源 — 业务域 & 模板定义

> 本文档定义了同步到 Dify 知识库所需的 **数据表来源**、**跨域关联关系** 和 **文本渲染模板**。
> 数据库：`ai_uat_db` @ `127.0.0.1:3306`
>
> **核心原则**：SQL 一行 = Dify 一条知识。每个查询必须保证一行一个实体，不重复不遗漏。

---

## 一、九大业务域数据表清单

### 1. 商品域

**核心表**

| 表名 | 说明 | 数据特性 |
|---|---|---|
| `ods_cb_cb_product_sku` | 商品 SKU 表 | SKU 粒度，含规格/肤质/适用季节等 |
| `ods_cb_cb_sku_effect_tag_image_view` | 商品标签功效视图 | SKU × 功效 × 标签 展开，需 GROUP BY |
| `ads_product_v` | 数据仓库维度商品表（推荐） | **一行一商品，EFFECT_NAME 已预聚合** |
| `ods_cb_cb_product_composition` | 成分表 | 独立成分维度 |
| `ods_cb_cb_spu_content` | SPU 内容关系表 | SPU ↔ 内容关联 |

**基础关联表**

| 表名 | 说明 |
|---|---|
| `ods_cb_cb_brand` | 品牌表 |
| `ods_cb_cb_category` | 品类表（PARENT_ID 自关联三级） |
| `ods_cb_cb_effect` | 功效表 |
| `ods_cb_cb_scene_tag` | 场景标签表 |

- **关联键**：`SPU_ID`、`ITEM_CODE`(即 ITEM_IDNT)、`BRAND_ID`(即 BRAND_IDNT)、`CATEGORY_ID`

---

### 2. 店铺 / 区域域

**核心表**

| 表名 | 说明 | 数据特性 |
|---|---|---|
| `dim_organization` | 店铺表 | 自含 FIN_PROVINCE / FIN_CITY_CH，无需 JOIN |
| `itf_wdc2ai_dim_region` | 城市信息表 | 省市区编码+名称 |

- **关联键**：`LOC_IDNT`、`DISTT_IDNT`、`REGN_IDNT`

---

### 3. 促销域

**核心表**

| 表名 | 说明 |
|---|---|
| `ods_dm_promotion` | 促销推广表（ITEM_IDS / STORE_CODES 为逗号分隔字符串） |
| `ods_dm_promotion_tag` | 促销标签表 |

- **关联键**：`PROMOTION_ID`
- **删除标记**：`DELETE_MARK` varchar，`!= '1'` 为有效

---

### 4. 内容 / 社区域

**试用相关**

| 表名 | 说明 |
|---|---|
| `ods_dm_trial_theme` | 试用主题表 |
| `ods_dm_trial_report` | 试用报告表 |
| `ods_dm_trial_activity_sku` | 试用活动关联商品表 |

**话题贴相关**

| 表名 | 说明 |
|---|---|
| `ods_dm_theme_posts` | 话题贴表 |
| `ods_dm_theme_posts_item_ref` | 话题贴关联商品表（SPU_ID + ITEM_CODE） |
| `ods_dm_theme_posts_ref` | 话题贴话题关联表 |

**PGC 相关**

| 表名 | 说明 |
|---|---|
| `ods_dm_pgc` | PGC 内容表 |
| `ods_dm_pgc_item` | PGC 关联商品表（SPU_ID） |
| `ods_dm_pgc_theme_ref` | PGC 话题关联表 |

- **关联键**：`THEME_ID`、`POSTS_ID`、`PGC_ID`、`SPU_ID`、`ITEM_CODE`

---

### 5. 搜索域

**核心表**

| 表名 | 说明 |
|---|---|
| `ods_dm_item_search_hot_trend` | 搜索热点（HOT_NAME + WORD） |
| `ods_dm_item_search_hot_word` | 搜索热词（WORD） |
| `ods_dm_item_search_key_word` | 关键词库（WORD + TYPE） |

---

### 6. 客服 / 知识库域

**核心表**

| 表名 | 说明 |
|---|---|
| `ods_omni_cos_questions` | 问题库（TITLE + CONTENT） |
| `ods_omni_cos_common_phrases` | 常用语（CONTENT） |
| `ods_omni_cos_faq_knowledge` | FAQ 知识库（CONTENT + ANSWER） |

- **特性**：无 DELETE_MARK 字段

---

### 8. 榜单域

**核心表**

| 表名 | 说明 |
|---|---|
| `ods_dm_intelligent_ranking_lists` | 品类热销榜单（RANKING_TITLE, CALC_FUNC, DATE_TYPE） |
| `ods_dm_intelligent_spu_rankings` | 商品排名表（LIST_ID, RANK, POPULARITY） |

- **关联键**：`ranking_lists.ID` = `spu_rankings.LIST_ID`

---

## 二、跨域关联关系

| 源域 | 目标域 | 关联方式 |
|---|---|---|
| 商品域 | 店铺 / 区域域 | 无直接外键，通过促销 STORE_CODES 间接关联 |
| 商品域 | 促销域 | `ITEM_IDS`（逗号分隔字符串） |
| 商品域 | 内容 / 社区域 | `SPU_ID`、`ITEM_CODE` |
| 商品域 | 榜单域 | `SPU_ID`、`BRAND_ID`、`CATEGORY_ID` |

---

## 三、全局统一关联键

| 分类 | 键名 |
|---|---|
| 基础键 | `SPU_ID`、`ITEM_CODE`、`BRAND_ID`、`CATEGORY_ID` |
| 内容活动键 | `THEME_ID`、`PROMOTION_ID`、`LOC_IDNT` |
| 榜单用户键 | `LIST_ID`、`POSTS_ID`、`PGC_ID` |

---

## 四、十大业务场景标准模板 & SQL

> **设计原则**
> - 一行 = 一条知识 = Dify 的一个 segment
> - 避免重复：GROUP BY 聚合，一个实体只出一条
> - NULL 处理：IFNULL 排除空字段，保证模板渲染后语义完整

---

### 1. SKU 商品信息模板

```
商品 {SKU_NAME}，编码 {ITEM_CODE}，品牌 {BRAND_NAME}，属于 {CATEGORY_L1}>{CATEGORY_L2}>{CATEGORY_L3}
售价 {PRICE} 元，规格 {SPEC}，净含量 {NET_CONTENT}，质地 {TEXTURE}
主要功效：{EFFECT_NAME}，适用人群：{APPLICABLE_POPULATION}
适用肤质：{SKIN_TYPE}，适用季节：{APPLICABLE_SEASON}，保质期：{SHELF_LIFE}
产品卖点：{INTRO_PART}，主要成分：{COMPOSITION_NAME}
```

**对应 SQL**

```sql
-- 主表：ads_product_v（一行一商品，EFFECT_NAME 已预聚合，无需 GROUP BY）
SELECT
    IFNULL(SPU_NAME_CN, ITEM_DESC)                        AS SKU_NAME,
    ITEM_IDNT                                              AS ITEM_CODE,
    BRAND_NAME,
    CB_LEVEL1_CATEGORY_NAME                                AS CATEGORY_L1,
    CB_LEVEL2_CATEGORY_NAME                                AS CATEGORY_L2,
    CB_LEVEL3_CATEGORY_NAME                                AS CATEGORY_L3,
    PRICE,
    SPECS                                                  AS SPEC,
    NET_CONTENT,
    TEXTURE,
    EFFECT_NAME,
    APPLICABLE_POPULATION,
    SKIN_TYPE,
    APPLICABLE_SEASON,
    SHELF_LIFE,
    INTRO                                                  AS INTRO_PART,
    COMPOSITION_NAME
FROM ads_product_v
WHERE MS_STATUS = 1
    AND ITEM_DESC IS NOT NULL;
```

---

### 2. 品牌商品列表模板

```
品牌：{BRAND_NAME}
旗下在售商品 {SKU_COUNT} 件：{PRODUCTS_LIST}
```

**对应 SQL**

```sql
SELECT
    p.BRAND_NAME,
    COUNT(*)                                                AS SKU_COUNT,
    GROUP_CONCAT(
        CONCAT(IFNULL(p.SPU_NAME_CN, p.ITEM_DESC), '，售价 ', p.PRICE, '元')
        ORDER BY p.PRICE SEPARATOR '；'
    )                                                      AS PRODUCTS_LIST
FROM ads_product_v p
WHERE p.MS_STATUS = 1
    AND p.BRAND_NAME IS NOT NULL
GROUP BY p.BRAND_NAME;
```

---

### 3. 品类商品列表模板

```
品类：{CATEGORY_L1} > {CATEGORY_L2} > {CATEGORY_L3}，该品类下在售商品 {COUNT} 件：{PRODUCTS_LIST}
```

**对应 SQL**

```sql
SELECT
    CB_LEVEL1_CATEGORY_NAME                                AS CATEGORY_L1,
    CB_LEVEL2_CATEGORY_NAME                                AS CATEGORY_L2,
    CB_LEVEL3_CATEGORY_NAME                                AS CATEGORY_L3,
    COUNT(*)                                                AS COUNT,
    GROUP_CONCAT(
        CONCAT(IFNULL(SPU_NAME_CN, ITEM_DESC), '，售价 ', PRICE, '元')
        ORDER BY PRICE SEPARATOR '；'
    )                                                      AS PRODUCTS_LIST
FROM ads_product_v
WHERE MS_STATUS = 1
    AND CB_LEVEL3_CATEGORY_NAME IS NOT NULL
GROUP BY CB_LEVEL1_CATEGORY_NAME, CB_LEVEL2_CATEGORY_NAME, CB_LEVEL3_CATEGORY_NAME;
```

---

### 4. 促销活动模板

```
促销活动：{PROMOTION_NAME}
活动时间：{START_TIME} 至 {END_TIME}，状态：{STATUS_DESC}
参与商品编码：{ITEM_IDS}
适用门店编码：{STORE_CODES}
```

**对应 SQL**

```sql
SELECT
    p.PROMOTION_NAME,
    p.START_TIME,
    p.END_TIME,
    CASE
        WHEN p.SUSPENDED = '1' THEN '已暂停'
        WHEN NOW() < p.START_TIME THEN '未开始'
        WHEN NOW() > p.END_TIME THEN '已结束'
        ELSE '进行中'
    END                                                    AS STATUS_DESC,
    p.ITEM_IDS,
    p.STORE_CODES,
    tag.CUSTOM_NAME                                        AS TAG_NAME
FROM ods_dm_promotion p
    LEFT JOIN ods_dm_promotion_tag tag
        ON p.PROMOTION_ID = tag.PROMOTION_ID AND tag.DELETE_MARK != '1'
WHERE p.DELETE_MARK != '1';
```

---

### 5. 试用 / 话题 / PGC 内容模板

```
试用主题：{THEME_NAME} - {DESCRIPTION}
试用报告：标题 {REPORT_TITLE}，关联商品 {ITEMS_TEXT}，点赞数 {PRAISE_COUNT}
话题帖子：标题 {TITLE}，内容摘要 {CONTENT_PART}，关联商品 {ITEMS_TEXT}
PGC 内容：标题 {TITLE}，分类 {CLASSIFY_DESC}，关联商品 {ITEMS_TEXT}
```

**对应 SQL**

```sql
-- ① 试用报告（一行一条报告）
SELECT
    t.THEME_NAME,
    t.DESCRIPTION,
    r.REPORT_TITLE,
    r.PRAISE_COUNT,
    GROUP_CONCAT(DISTINCT act.ITEM_NAME SEPARATOR '，') AS ITEMS_TEXT
FROM ods_dm_trial_theme t
    INNER JOIN ods_dm_trial_report r ON t.ID = r.THEME_ID
    LEFT JOIN ods_dm_trial_activity_sku act ON t.ID = act.TRIAL_ACTIVITY_ID
WHERE t.DELETE_MARK != '1'
    AND r.DELETE_MARK != '1'
    AND r.SHELF_STATUS = '1'
GROUP BY t.ID, r.ID, t.THEME_NAME, t.DESCRIPTION, r.REPORT_TITLE, r.PRAISE_COUNT;

-- ② 话题贴（一行一条帖子）
SELECT
    p.TITLE,
    LEFT(p.CONTENT, 500)                                    AS CONTENT_PART,
    p.PRAISE_COUNT,
    GROUP_CONCAT(DISTINCT ref.BRAND_NAME, ' ', ref.SPU_ID SEPARATOR '，') AS ITEMS_TEXT
FROM ods_dm_theme_posts p
    LEFT JOIN ods_dm_theme_posts_item_ref ref ON p.ID = ref.POSTS_ID AND ref.DELETE_MARK != '1'
WHERE p.DELETE_MARK != '1'
    AND p.SHELF_STATUS = '1'
GROUP BY p.ID, p.TITLE, p.CONTENT, p.PRAISE_COUNT;

-- ③ PGC 内容（一行一条 PGC）
SELECT
    pgc.TITLE,
    pgc.CLASSIFY                                            AS CLASSIFY_DESC,
    pgc.PRAISE_COUNT,
    GROUP_CONCAT(DISTINCT pi.BRAND_NAME, ' ', pi.SPU_ID SEPARATOR '，') AS ITEMS_TEXT
FROM ods_dm_pgc pgc
    LEFT JOIN ods_dm_pgc_item pi ON pgc.ID = pi.PGC_ID AND pi.DELETE_MARK != '1'
WHERE pgc.DELETE_MARK != '1'
    AND pgc.SHELF_STATUS = '1'
GROUP BY pgc.ID, pgc.TITLE, pgc.CLASSIFY, pgc.PRAISE_COUNT;
```

---

### 6. 门店区域信息模板

```
门店「{STORE_NAME}」，位于 {PROVINCE_NAME} | {CITY_NAME}，门店编码 {STORE_CODE}
```

**对应 SQL**

```sql
-- dim_organization 自含省市区字段，无需 JOIN
SELECT
    LOC_DESC                                                AS STORE_NAME,
    LOC_IDNT                                                AS STORE_CODE,
    FIN_PROVINCE                                            AS PROVINCE_NAME,
    FIN_CITY_CH                                             AS CITY_NAME
FROM dim_organization
WHERE LOC_DESC IS NOT NULL
    AND FIN_PROVINCE IS NOT NULL;
```

---

### 7. 热销榜单模板

```
热销榜单「{LIST_NAME}」，统计维度 {CALC_FUNC_DESC}，时间口径 {DATE_TYPE_DESC}
品类：{CATEGORY_INFO}
排名：{RANKING_LIST}
```

**对应 SQL**

```sql
SELECT
    rl.RANKING_TITLE                                        AS LIST_NAME,
    rl.CALC_FUNC                                            AS CALC_FUNC_DESC,
    rl.DATE_TYPE                                            AS DATE_TYPE_DESC,
    CONCAT_WS(' > ',
        NULLIF(rl.LEVEL1_CATEGORY_NAME, ''),
        NULLIF(rl.LEVEL2_CATEGORY_NAME, ''),
        NULLIF(rl.LEVEL3_CATEGORY_NAME, '')
    )                                                      AS CATEGORY_INFO,
    GROUP_CONCAT(
        CONCAT(sr.RANK, '. ', IFNULL(p.SPU_NAME_CN, p.ITEM_DESC), '（热度 ', sr.POPULARITY, '）')
        ORDER BY sr.RANK SEPARATOR '；'
    )                                                      AS RANKING_LIST
FROM ods_dm_intelligent_ranking_lists rl
    LEFT JOIN ods_dm_intelligent_spu_rankings sr ON rl.ID = sr.LIST_ID
    LEFT JOIN ads_product_v p ON sr.SPU_ID = p.SPU_ID
WHERE rl.SWITCH = '1'
GROUP BY rl.ID, rl.RANKING_TITLE, rl.CALC_FUNC, rl.DATE_TYPE,
         rl.LEVEL1_CATEGORY_NAME, rl.LEVEL2_CATEGORY_NAME, rl.LEVEL3_CATEGORY_NAME;
```

---

### 8. 搜索配置模板

```
搜索配置「{CONFIG_TYPE_DESC}」：{WORD}
```

**对应 SQL**

```sql
-- ① 搜索热点（一行一条热点）
SELECT
    '搜索热点'                                              AS CONFIG_TYPE_DESC,
    HOT_NAME                                                AS WORD,
    START_TIME,
    END_TIME
FROM ods_dm_item_search_hot_trend
WHERE DELETE_MARK != '1'
    AND IS_EFFECT = '1';

-- ② 搜索热词（一行一条热词）
SELECT
    '搜索热词'                                              AS CONFIG_TYPE_DESC,
    WORD
FROM ods_dm_item_search_hot_word
WHERE DELETE_MARK != '1'
    AND IS_EFFECT = '1';

-- ③ 关键词库（一行一条关键词）
SELECT
    '关键词库'                                              AS CONFIG_TYPE_DESC,
    WORD,
    TYPE                                                    AS WORD_TYPE
FROM ods_dm_item_search_key_word
WHERE DELETE_MARK != '1'
    AND IS_EFFECT = '1';
```

---

### 9. 客服知识库 QA 模板

```
问：{QUESTION}
答：{ANSWER}
```

**对应 SQL**

```sql
-- ① 问题库（TITLE = 问，CONTENT = 答，一行一条）
SELECT
    TITLE                                                   AS QUESTION,
    CONTENT                                                 AS ANSWER
FROM ods_omni_cos_questions
WHERE TITLE IS NOT NULL;

-- ② 常用语（CONTENT = 答，一行一条）
SELECT
    CONCAT('常用语：', CONTENT)                              AS QUESTION,
    CONTENT                                                 AS ANSWER
FROM ods_omni_cos_common_phrases
WHERE CONTENT IS NOT NULL;

-- ③ FAQ 知识库（CONTENT = 问，ANSWER = 答，一行一条）
SELECT
    CONTENT                                                 AS QUESTION,
    ANSWER,
    KEYWORD,
    SIMILARQUESTION
FROM ods_omni_cos_faq_knowledge
WHERE CONTENT IS NOT NULL
    AND ANSWER IS NOT NULL;
```

---

### 10. 功效 / 场景 / 成分标签模板

```
功效标签：{NAME}（类型 {TYPE}，关联SKU数 {TOTAL_SKU}）
场景标签：{NAME}（层级 {SCENE_LEVEL}）
成分标签：{COMPOSITION_NAME}，介绍 {INTRODUCTION}，安全风险 {SAFETY_RISK}，孕妇可用：{PREGNANT_SAFE}
```

**对应 SQL**

```sql
-- ① 功效标签（一行一条功效）
SELECT
    '功效'                                                  AS TAG_TYPE,
    NAME                                                    AS EFFECT_NAME,
    TYPE                                                    AS EFFECT_TYPE,
    TOTAL_SKU
FROM ods_cb_cb_effect
WHERE STATUS = 1;

-- ② 场景标签（一行一条场景）
SELECT
    '场景'                                                  AS TAG_TYPE,
    NAME                                                    AS TAG_NAME,
    SCENE_LEVEL,
    PATH
FROM ods_cb_cb_scene_tag
WHERE STATUS = '1';

-- ③ 成分标签（一行一条成分）
SELECT
    '成分'                                                  AS TAG_TYPE,
    COMPOSITION_NAME,
    INTRODUCTION,
    SAFETY_RISK,
    CASE PREGNANT_BANT WHEN 1 THEN '孕妇慎用' ELSE '孕妇可用' END AS PREGNANT_SAFE
FROM ods_cb_cb_product_composition
WHERE STATUS = 1;
```

---

## 五、knowledge_config 种子数据

> 以下 INSERT 语句应在 `knowledge_dal` 建表完成后执行，作为 `knowledge_sync_core` Job 运行的前置数据。
> 每行 = 一个知识库同步配置 = Dify 一个 Dataset。

```sql
-- ========================================
-- 知识库同步配置种子数据（knowledge_config）
-- 执行前提：knowledge_dal 任务的 4 张表已创建
-- ========================================

-- 1. SKU 商品信息
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    'SKU商品信息',
    'SELECT IFNULL(SPU_NAME_CN, ITEM_DESC) AS SKU_NAME, ITEM_IDNT AS ITEM_CODE, BRAND_NAME, CB_LEVEL1_CATEGORY_NAME AS CATEGORY_L1, CB_LEVEL2_CATEGORY_NAME AS CATEGORY_L2, CB_LEVEL3_CATEGORY_NAME AS CATEGORY_L3, PRICE, SPECS AS SPEC, NET_CONTENT, TEXTURE, EFFECT_NAME, APPLICABLE_POPULATION, SKIN_TYPE, APPLICABLE_SEASON, SHELF_LIFE, INTRO AS INTRO_PART, COMPOSITION_NAME FROM ads_product_v WHERE MS_STATUS = 1 AND ITEM_DESC IS NOT NULL',
    'ITEM_CODE',
    'SKU_NAME',
    '商品 {SKU_NAME}，编码 {ITEM_CODE}，品牌 {BRAND_NAME}，属于 {CATEGORY_L1}>{CATEGORY_L2}>{CATEGORY_L3}\n售价 {PRICE} 元，规格 {SPEC}，净含量 {NET_CONTENT}，质地 {TEXTURE}\n主要功效：{EFFECT_NAME}，适用人群：{APPLICABLE_POPULATION}\n适用肤质：{SKIN_TYPE}，适用季节：{APPLICABLE_SEASON}，保质期：{SHELF_LIFE}\n产品卖点：{INTRO_PART}，主要成分：{COMPOSITION_NAME}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 2. 品牌商品列表
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '品牌商品列表',
    'SELECT p.BRAND_NAME, COUNT(*) AS SKU_COUNT, GROUP_CONCAT(CONCAT(IFNULL(p.SPU_NAME_CN, p.ITEM_DESC), ''，售价 '', p.PRICE, ''元'') ORDER BY p.PRICE SEPARATOR ''；'') AS PRODUCTS_LIST FROM ads_product_v p WHERE p.MS_STATUS = 1 AND p.BRAND_NAME IS NOT NULL GROUP BY p.BRAND_NAME',
    'BRAND_NAME',
    'BRAND_NAME',
    '品牌：{BRAND_NAME}\n旗下在售商品 {SKU_COUNT} 件：{PRODUCTS_LIST}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 3. 品类商品列表
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '品类商品列表',
    'SELECT CB_LEVEL1_CATEGORY_NAME AS CATEGORY_L1, CB_LEVEL2_CATEGORY_NAME AS CATEGORY_L2, CB_LEVEL3_CATEGORY_NAME AS CATEGORY_L3, COUNT(*) AS COUNT, GROUP_CONCAT(CONCAT(IFNULL(SPU_NAME_CN, ITEM_DESC), ''，售价 '', PRICE, ''元'') ORDER BY PRICE SEPARATOR ''；'') AS PRODUCTS_LIST FROM ads_product_v WHERE MS_STATUS = 1 AND CB_LEVEL3_CATEGORY_NAME IS NOT NULL GROUP BY CB_LEVEL1_CATEGORY_NAME, CB_LEVEL2_CATEGORY_NAME, CB_LEVEL3_CATEGORY_NAME',
    'CATEGORY_L3',
    'CATEGORY_L3',
    '品类：{CATEGORY_L1} > {CATEGORY_L2} > {CATEGORY_L3}，该品类下在售商品 {COUNT} 件：{PRODUCTS_LIST}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 4. 促销活动
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '促销活动',
    'SELECT p.PROMOTION_NAME, p.START_TIME, p.END_TIME, CASE WHEN p.SUSPENDED = ''1'' THEN ''已暂停'' WHEN NOW() < p.START_TIME THEN ''未开始'' WHEN NOW() > p.END_TIME THEN ''已结束'' ELSE ''进行中'' END AS STATUS_DESC, p.ITEM_IDS, p.STORE_CODES, tag.CUSTOM_NAME AS TAG_NAME FROM ods_dm_promotion p LEFT JOIN ods_dm_promotion_tag tag ON p.PROMOTION_ID = tag.PROMOTION_ID AND tag.DELETE_MARK != ''1'' WHERE p.DELETE_MARK != ''1''',
    'PROMOTION_NAME',
    'PROMOTION_NAME',
    '促销活动：{PROMOTION_NAME}\n活动时间：{START_TIME} 至 {END_TIME}，状态：{STATUS_DESC}\n参与商品编码：{ITEM_IDS}\n适用门店编码：{STORE_CODES}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 5a. 试用报告
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '试用报告',
    'SELECT t.THEME_NAME, t.DESCRIPTION, r.REPORT_TITLE, r.PRAISE_COUNT, GROUP_CONCAT(DISTINCT act.ITEM_NAME SEPARATOR ''，'') AS ITEMS_TEXT FROM ods_dm_trial_theme t INNER JOIN ods_dm_trial_report r ON t.ID = r.THEME_ID LEFT JOIN ods_dm_trial_activity_sku act ON t.ID = act.TRIAL_ACTIVITY_ID WHERE t.DELETE_MARK != ''1'' AND r.DELETE_MARK != ''1'' AND r.SHELF_STATUS = ''1'' GROUP BY t.ID, r.ID, t.THEME_NAME, t.DESCRIPTION, r.REPORT_TITLE, r.PRAISE_COUNT',
    'REPORT_TITLE',
    'REPORT_TITLE',
    '试用主题：{THEME_NAME} - {DESCRIPTION}\n试用报告：标题 {REPORT_TITLE}，关联商品 {ITEMS_TEXT}，点赞数 {PRAISE_COUNT}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 5b. 话题贴
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '话题贴',
    'SELECT p.TITLE, LEFT(p.CONTENT, 500) AS CONTENT_PART, p.PRAISE_COUNT, GROUP_CONCAT(DISTINCT ref.BRAND_NAME, '' '', ref.SPU_ID SEPARATOR ''，'') AS ITEMS_TEXT FROM ods_dm_theme_posts p LEFT JOIN ods_dm_theme_posts_item_ref ref ON p.ID = ref.POSTS_ID AND ref.DELETE_MARK != ''1'' WHERE p.DELETE_MARK != ''1'' AND p.SHELF_STATUS = ''1'' GROUP BY p.ID, p.TITLE, p.CONTENT, p.PRAISE_COUNT',
    'TITLE',
    'TITLE',
    '话题帖子：标题 {TITLE}，内容摘要 {CONTENT_PART}，关联商品 {ITEMS_TEXT}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 5c. PGC 内容
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    'PGC内容',
    'SELECT pgc.TITLE, pgc.CLASSIFY AS CLASSIFY_DESC, pgc.PRAISE_COUNT, GROUP_CONCAT(DISTINCT pi.BRAND_NAME, '' '', pi.SPU_ID SEPARATOR ''，'') AS ITEMS_TEXT FROM ods_dm_pgc pgc LEFT JOIN ods_dm_pgc_item pi ON pgc.ID = pi.PGC_ID AND pi.DELETE_MARK != ''1'' WHERE pgc.DELETE_MARK != ''1'' AND pgc.SHELF_STATUS = ''1'' GROUP BY pgc.ID, pgc.TITLE, pgc.CLASSIFY, pgc.PRAISE_COUNT',
    'TITLE',
    'TITLE',
    'PGC 内容：标题 {TITLE}，分类 {CLASSIFY_DESC}，关联商品 {ITEMS_TEXT}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 6. 门店区域信息
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '门店区域信息',
    'SELECT LOC_DESC AS STORE_NAME, LOC_IDNT AS STORE_CODE, FIN_PROVINCE AS PROVINCE_NAME, FIN_CITY_CH AS CITY_NAME FROM dim_organization WHERE LOC_DESC IS NOT NULL AND FIN_PROVINCE IS NOT NULL',
    'STORE_CODE',
    'STORE_NAME',
    '门店「{STORE_NAME}」，位于 {PROVINCE_NAME} | {CITY_NAME}，门店编码 {STORE_CODE}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 7. 热销榜单
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '热销榜单',
    'SELECT rl.RANKING_TITLE AS LIST_NAME, rl.CALC_FUNC AS CALC_FUNC_DESC, rl.DATE_TYPE AS DATE_TYPE_DESC, CONCAT_WS('' > '', NULLIF(rl.LEVEL1_CATEGORY_NAME, ''''), NULLIF(rl.LEVEL2_CATEGORY_NAME, ''''), NULLIF(rl.LEVEL3_CATEGORY_NAME, '''')) AS CATEGORY_INFO, GROUP_CONCAT(CONCAT(sr.RANK, ''. '', IFNULL(p.SPU_NAME_CN, p.ITEM_DESC), ''（热度 '', sr.POPULARITY, ''）'') ORDER BY sr.RANK SEPARATOR ''；'') AS RANKING_LIST FROM ods_dm_intelligent_ranking_lists rl LEFT JOIN ods_dm_intelligent_spu_rankings sr ON rl.ID = sr.LIST_ID LEFT JOIN ads_product_v p ON sr.SPU_ID = p.SPU_ID WHERE rl.SWITCH = ''1'' GROUP BY rl.ID, rl.RANKING_TITLE, rl.CALC_FUNC, rl.DATE_TYPE, rl.LEVEL1_CATEGORY_NAME, rl.LEVEL2_CATEGORY_NAME, rl.LEVEL3_CATEGORY_NAME',
    'LIST_NAME',
    'LIST_NAME',
    '热销榜单「{LIST_NAME}」，统计维度 {CALC_FUNC_DESC}，时间口径 {DATE_TYPE_DESC}\n品类：{CATEGORY_INFO}\n排名：{RANKING_LIST}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 8a. 搜索热点
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '搜索热点',
    'SELECT ''搜索热点'' AS CONFIG_TYPE_DESC, HOT_NAME AS WORD, START_TIME, END_TIME FROM ods_dm_item_search_hot_trend WHERE DELETE_MARK != ''1'' AND IS_EFFECT = ''1''',
    'WORD',
    'WORD',
    '搜索配置「{CONFIG_TYPE_DESC}」：{WORD}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 8b. 搜索热词
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '搜索热词',
    'SELECT ''搜索热词'' AS CONFIG_TYPE_DESC, WORD FROM ods_dm_item_search_hot_word WHERE DELETE_MARK != ''1'' AND IS_EFFECT = ''1''',
    'WORD',
    'WORD',
    '搜索配置「{CONFIG_TYPE_DESC}」：{WORD}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 8c. 关键词库
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '关键词库',
    'SELECT ''关键词库'' AS CONFIG_TYPE_DESC, WORD, TYPE AS WORD_TYPE FROM ods_dm_item_search_key_word WHERE DELETE_MARK != ''1'' AND IS_EFFECT = ''1''',
    'WORD',
    'WORD',
    '搜索配置「{CONFIG_TYPE_DESC}」：{WORD}（类型：{WORD_TYPE}）',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 9a. 问题库
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '客服问题库',
    'SELECT TITLE AS QUESTION, CONTENT AS ANSWER FROM ods_omni_cos_questions WHERE TITLE IS NOT NULL',
    'QUESTION',
    'QUESTION',
    '问：{QUESTION}\n答：{ANSWER}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 9b. FAQ 知识库
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    'FAQ知识库',
    'SELECT CONTENT AS QUESTION, ANSWER, KEYWORD, SIMILARQUESTION FROM ods_omni_cos_faq_knowledge WHERE CONTENT IS NOT NULL AND ANSWER IS NOT NULL',
    'QUESTION',
    'QUESTION',
    '问：{QUESTION}\n答：{ANSWER}',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 10a. 功效标签
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '功效标签',
    'SELECT ''功效'' AS TAG_TYPE, NAME AS EFFECT_NAME, TYPE AS EFFECT_TYPE, TOTAL_SKU FROM ods_cb_cb_effect WHERE STATUS = 1',
    'EFFECT_NAME',
    'EFFECT_NAME',
    '功效标签：{EFFECT_NAME}（类型 {EFFECT_TYPE}，关联SKU数 {TOTAL_SKU}）',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 10b. 场景标签
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '场景标签',
    'SELECT ''场景'' AS TAG_TYPE, NAME AS TAG_NAME, SCENE_LEVEL, PATH FROM ods_cb_cb_scene_tag WHERE STATUS = ''1''',
    'TAG_NAME',
    'TAG_NAME',
    '场景标签：{TAG_NAME}（层级 {SCENE_LEVEL}）',
    'automatic', NULL, 800, 'high_quality', 1
);

-- 10c. 成分标签
INSERT INTO ews_ai_knowledge_config (dataset_name, query_sql, source_id_field, source_title_field, content_template, chunk_mode, chunk_separator, chunk_max_tokens, indexing_technique, sync_enabled)
VALUES (
    '成分标签',
    'SELECT ''成分'' AS TAG_TYPE, COMPOSITION_NAME, INTRODUCTION, SAFETY_RISK, CASE PREGNANT_BANT WHEN 1 THEN ''孕妇慎用'' ELSE ''孕妇可用'' END AS PREGNANT_SAFE FROM ods_cb_cb_product_composition WHERE STATUS = 1',
    'COMPOSITION_NAME',
    'COMPOSITION_NAME',
    '成分标签：{COMPOSITION_NAME}，介绍 {INTRODUCTION}，安全风险 {SAFETY_RISK}，孕妇可用：{PREGNANT_SAFE}',
    'automatic', NULL, 800, 'high_quality', 1
);
```

---

## 六、任务执行顺序

```
① knowledge_dal           → 建表（knowledge_config 等 4 张表）
② knowledge_dify_integration → DifyKnowledgeClient 封装
③ knowledge_sync_data     → 往 knowledge_config 灌入 18 条种子配置（本文档第五章）
④ knowledge_sync_core     → PowerJob Job 读 knowledge_config → 执行同步
⑤ knowledge_admin_crud    → 管理后台 CRUD（可在运行时增删改配置）
```
