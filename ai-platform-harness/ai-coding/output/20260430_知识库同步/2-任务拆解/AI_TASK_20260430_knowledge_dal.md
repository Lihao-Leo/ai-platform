# AI 开发任务单

## 📋 基本信息
- **需求名称**：知识库同步 - 数据访问层（DAL）
- **需求日期**：2026-04-30
- **目标服务**：☐ ai-gateway　　☑ ai-knowledge-server
- **关联技术方案**：`docs/技术方案_知识库同步.md`

## 🎯 本次需要实现的功能
1. 创建 ews_ai_sync 数据库 DDL 脚本（4 张核心表）：
   - ews_ai_knowledge_config（知识库同步配置）
   - ews_ai_knowledge_document_mapping（文档映射，追踪同步状态）
   - ews_ai_knowledge_sync_record（同步记录）
   - ews_ai_sync_fail_detail（同步失败详情）
2. 创建 DO 实体类（继承 BaseDO，含 @TableField、@TableLogic、isDeleted）
3. 创建 Mapper 接口（继承 BaseMapper，含分页查询方法）
4. 创建 XML Mapper（含条件查询、软删除过滤）

## 📦 需要新增/修改的文件

### knowledge-server
| 层 | 文件 | 新增/修改 |
|---|---|---|
| Controller | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Biz | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Service | | ☐ 新增　☐ 修改　☑ 不涉及 |
| DTO / Request / Response | | ☐ 新增　☐ 修改　☑ 不涉及 |
| DO | dal/dataobject/KnowledgeConfigDO.java | ☑ 新增　☐ 修改 |
| DO | dal/dataobject/KnowledgeDocumentMappingDO.java | ☑ 新增　☐ 修改 |
| DO | dal/dataobject/SyncRecordDO.java | ☑ 新增　☐ 修改 |
| DO | dal/dataobject/SyncFailDetailDO.java | ☑ 新增　☐ 修改 |
| Mapper | dal/mysql/KnowledgeConfigMapper.java | ☑ 新增　☐ 修改 |
| Mapper | dal/mysql/KnowledgeDocumentMappingMapper.java | ☑ 新增　☐ 修改 |
| Mapper | dal/mysql/SyncRecordMapper.java | ☑ 新增　☐ 修改 |
| Mapper | dal/mysql/SyncFailDetailMapper.java | ☑ 新增　☐ 修改 |
| XML | resources/mapper/KnowledgeConfigMapper.xml | ☑ 新增　☐ 修改 |
| XML | resources/mapper/KnowledgeDocumentMappingMapper.xml | ☑ 新增　☐ 修改 |
| XML | resources/mapper/SyncRecordMapper.xml | ☑ 新增　☐ 修改 |
| XML | resources/mapper/SyncFailDetailMapper.xml | ☑ 新增　☐ 修改 |
| integration | | ☐ 新增　☐ 修改　☑ 不涉及 |

### ai-gateway
| 类型 | 文件 | 新增/修改 |
|---|---|---|
| Filter | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Config | | ☐ 新增　☐ 修改　☑ 不涉及 |
| Error | | ☐ 新增　☐ 修改　☑ 不涉及 |

### 数据库
- [☑] 新增 DDL（4 张核心表）
- [ ] 修改表结构
- [ ] 不涉及

## 🔗 关键表结构说明

### knowledge_config（知识库同步配置）
核心字段：dataset_id / dataset_name / query_sql / source_id_field / content_template / chunk_mode / chunk_separator / chunk_max_tokens / indexing_technique / sync_enabled

### knowledge_document_mapping（文档映射）
核心字段：dataset_id / config_id / source_id / source_title / dify_document_id / content_hash / content_text / sync_status(PENDING/SYNCED/FAILED/DELETED) / last_sync_time
唯一索引：uk_source(dataset_id, config_id, source_id)

### sync_record（同步记录）
核心字段：sync_date / dataset_id / dataset_name / status(RUNNING/SUCCESS/FAILED) / total_count / insert_count / update_count / skip_count / delete_count / fail_count / cost_ms

### sync_fail_detail（同步失败详情）
核心字段：record_id / source_id / source_title / fail_reason / status(PENDING/RETRIED/IGNORED)

## 🔗 调用层级图

```
┌──────────────────────────────────────────────────────────────────┐
│                        表关系 & 索引                              │
│                                                                    │
│  knowledge_config (1) ──── config_id ──── (N) knowledge_document_mapping
│       │                                                │           │
│       │ dataset_id ──────────────────────────────── dataset_id     │
│       │                                                │           │
│       └──── (1) ──── dataset_id ──── (N) sync_record              │
│                            │                                       │
│                            └── record_id ──── (N) sync_fail_detail │
│                                                                    │
│  索引:                                                             │
│    knowledge_document_mapping: uk_source(dataset_id, config_id, source_id)  │
│    sync_record: idx_sync_date(sync_date), idx_status(status)       │
│    sync_fail_detail: idx_record_id(record_id), idx_status(status)  │
└──────────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────────┐
│                     DAL 层类关系                                   │
│                                                                    │
│  KnowledgeConfigMapper (interface)                                 │
│    └── extends BaseMapper<KnowledgeConfigDO>                      │
│    └── IPage<KnowledgeConfigDO> selectPageByCondition(...)        │
│                                                                    │
│  KnowledgeDocumentMappingMapper (interface)                        │
│    └── extends BaseMapper<KnowledgeDocumentMappingDO>             │
│    └── List<KnowledgeDocumentMappingDO> selectByConfigAndSourceIds│
│    └── IPage<KnowledgeDocumentMappingDO> selectPageByCondition    │
│                                                                    │
│  SyncRecordMapper (interface)                                      │
│    └── extends BaseMapper<SyncRecordDO>                           │
│    └── SyncRecordDO selectRunningByDatasetId(String datasetId)    │
│    └── IPage<SyncRecordDO> selectPageByCondition(...)             │
│                                                                    │
│  SyncFailDetailMapper (interface)                                  │
│    └── extends BaseMapper<SyncFailDetailDO>                       │
│    └── IPage<SyncFailDetailDO> selectPageByRecordId(...)          │
└──────────────────────────────────────────────────────────────────┘
```

## 📝 核心伪代码

### KnowledgeConfigDO

```java
@TableName("ews_ai_knowledge_config")
@Data
@EqualsAndHashCode(callSuper = true)
public class KnowledgeConfigDO extends BaseDO {

    @TableField("dataset_id")
    private String datasetId;           // Dify 知识库ID（首次同步时自动回填）

    @TableField("dataset_name")
    private String datasetName;         // Dify 知识库名称（同名复用同一知识库）

    @TableField("query_sql")
    private String querySql;            // 查询 SQL（从源表取数据）

    @TableField("source_id_field")
    private String sourceIdField;       // SQL 结果集中唯一标识列名（如 store_id）

    @TableField("content_template")
    private String contentTemplate;     // 内容拼装模板（占位符对应 SQL 列别名）

    @TableField("chunk_mode")
    private String chunkMode;           // 分块模式：automatic / custom

    @TableField("chunk_separator")
    private String chunkSeparator;      // 自定义分块分隔符

    @TableField("chunk_max_tokens")
    private Integer chunkMaxTokens;     // 自定义分块最大 token 数

    @TableField("indexing_technique")
    private String indexingTechnique;   // 索引方式：high_quality / economy

    @TableField("sync_enabled")
    private Integer syncEnabled;        // 是否启用同步: 0-禁用 1-启用

    @TableField("remark")
    private String remark;              // 备注

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;          // 逻辑删除: 0-正常 1-删除
}
```

### KnowledgeDocumentMappingDO

```java
@TableName("ews_ai_knowledge_document_mapping")
@Data
@EqualsAndHashCode(callSuper = true)
public class KnowledgeDocumentMappingDO extends BaseDO {

    @TableField("dataset_id")
    private String datasetId;

    @TableField("config_id")
    private Long configId;

    @TableField("source_id")
    private String sourceId;            // 源数据唯一ID（query_sql 结果集中的 source_id_field 值）

    @TableField("source_title")
    private String sourceTitle;

    @TableField("dify_document_id")
    private String difyDocumentId;      // Dify 文档ID

    @TableField("content_hash")
    private String contentHash;         // 拼装后文本的 MD5

    @TableField("content_text")
    private String contentText;         // 推送给 Dify 的完整文本内容

    @TableField("sync_status")
    private String syncStatus;          // PENDING / SYNCED / FAILED / DELETED

    @TableField("last_sync_time")
    private LocalDateTime lastSyncTime;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
```

### SyncRecordDO

```java
@TableName("ews_ai_knowledge_sync_record")
@Data
@EqualsAndHashCode(callSuper = true)
public class SyncRecordDO extends BaseDO {

    @TableField("sync_date")
    private LocalDate syncDate;

    @TableField("dataset_id")
    private String datasetId;

    @TableField("dataset_name")
    private String datasetName;

    @TableField("status")
    private String status;              // RUNNING / SUCCESS / FAILED

    @TableField("total_count")
    private Integer totalCount;

    @TableField("insert_count")
    private Integer insertCount;

    @TableField("update_count")
    private Integer updateCount;

    @TableField("skip_count")
    private Integer skipCount;

    @TableField("delete_count")
    private Integer deleteCount;

    @TableField("fail_count")
    private Integer failCount;

    @TableField("cost_ms")
    private Long costMs;

    @TableField("remark")
    private String remark;

    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
```

### KnowledgeConfigMapper.xml 示例

```xml
<mapper namespace="ps.lylb.ai.knowledge.dal.mysql.KnowledgeConfigMapper">

    <select id="selectPageByCondition"
            resultType="ps.lylb.ai.knowledge.dal.dataobject.KnowledgeConfigDO">
        SELECT * FROM ews_ai_knowledge_config
        WHERE is_deleted = 0
        <if test="request.datasetName != null and request.datasetName != ''">
            AND dataset_name LIKE CONCAT('%', #{request.datasetName}, '%')
        </if>
        <if test="request.syncEnabled != null">
            AND sync_enabled = #{request.syncEnabled}
        </if>
        ORDER BY create_time DESC
    </select>

</mapper>
```

### KnowledgeDocumentMappingMapper.xml 关键查询

```xml
<mapper namespace="ps.lylb.ai.knowledge.dal.mysql.KnowledgeDocumentMappingMapper">

    <!-- 查询指定配置下、已在 Dify 同步过的映射（用于增量检测） -->
    <select id="selectSyncedByConfigId"
            resultType="ps.lylb.ai.knowledge.dal.dataobject.KnowledgeDocumentMappingDO">
        SELECT * FROM ews_ai_knowledge_document_mapping
        WHERE is_deleted = 0
          AND config_id = #{configId}
          AND dataset_id = #{datasetId}
          AND sync_status = 'SYNCED'
    </select>

    <!-- 查询指定 sourceId 列表中不存在的（用于删除检测） -->
    <select id="selectOrphanedByConfigId"
            resultType="ps.lylb.ai.knowledge.dal.dataobject.KnowledgeDocumentMappingDO">
        SELECT * FROM ews_ai_knowledge_document_mapping
        WHERE is_deleted = 0
          AND config_id = #{configId}
          AND dataset_id = #{datasetId}
          AND sync_status = 'SYNCED'
          AND source_id NOT IN
        <foreach collection="foundSourceIds" item="sid" open="(" separator="," close=")">
            #{sid}
        </foreach>
    </select>

</mapper>
```

### SyncRecordMapper.xml 关键查询

```xml
<!-- 查询同 dataset 是否有运行中的任务（防并发） -->
<select id="selectRunningByDatasetId"
        resultType="ps.lylb.ai.knowledge.dal.dataobject.SyncRecordDO">
    SELECT * FROM ews_ai_knowledge_sync_record
    WHERE is_deleted = 0
      AND dataset_id = #{datasetId}
      AND status = 'RUNNING'
    LIMIT 1
</select>
```

## ⚠️ 必须遵守的规范
- 分层规范 → `.ai-harness/01_arch_overview.md`
- 编码规范 → `.ai-harness/02_code_std.md`
- 接口规范 → `.ai-harness/03_api_std.md`
- 技术规约 → `.ai-harness/04_tech_std.md`
- 业务约束 → `.ai-harness/05_biz_limit.md`
- 生成模板 → `.ai-harness/06_ai_constraint.md`

## ✅ 验收标准（AI 必须全部完成）
- [ ] DO 继承 BaseDO，加 @EqualsAndHashCode(callSuper = true)
- [ ] 所有业务字段 @TableField("column_name")
- [ ] 逻辑删除 isDeleted（列名 is_deleted），@TableLogic 注解
- [ ] DDL 所有字段 NOT NULL + DEFAULT + COMMENT
- [ ] XML 查询必须 WHERE is_deleted = 0
- [ ] SQL 安全（#{} 禁止 ${}）
- [ ] 分页签名 IPage<DO> method(Page<DO> page, @Param params)
- [ ] 索引命名：idx_{表名}_{列} / uk_{表名}_{列}
- [ ] 不跨层调用（DO 不出 dal 层）
- [ ] Harness 代码未修改
