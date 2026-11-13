package ps.lylb.ai.knowledge.dal.dataobject;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import ps.lylb.ai.knowledge.model.BaseDO;

import java.time.LocalDate;

/**
 * 同步记录 DO
 * 表: sync_record
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ews_ai_knowledge_sync_record")
public class SyncRecordDO extends BaseDO {

    /** 同步日期 */
    @TableField("sync_date")
    private LocalDate syncDate;

    /** Dify dataset_id */
    @TableField("dataset_id")
    private String datasetId;

    /** 知识库名称 */
    @TableField("dataset_name")
    private String datasetName;

    /** 同步状态 RUNNING/SUCCESS/FAILED */
    @TableField("status")
    private String status;

    /** 总数 */
    @TableField("total_count")
    private Integer totalCount;

    /** 新增数 */
    @TableField("insert_count")
    private Integer insertCount;

    /** 更新数 */
    @TableField("update_count")
    private Integer updateCount;

    /** 跳过数 */
    @TableField("skip_count")
    private Integer skipCount;

    /** 删除数 */
    @TableField("delete_count")
    private Integer deleteCount;

    /** 失败数 */
    @TableField("fail_count")
    private Integer failCount;

    /** chunk新增数 */
    @TableField("chunk_insert_count")
    private Integer chunkInsertCount;

    /** chunk更新数 */
    @TableField("chunk_update_count")
    private Integer chunkUpdateCount;

    /** chunk删除数 */
    @TableField("chunk_delete_count")
    private Integer chunkDeleteCount;

    /** 耗时(ms) */
    @TableField("cost_ms")
    private Long costMs;

    /** 备注 */
    @TableField("remark")
    private String remark;

    /** 逻辑删除 0-正常 1-删除 */
    @TableField("is_deleted")
    @TableLogic
    private Integer isDeleted;
}
