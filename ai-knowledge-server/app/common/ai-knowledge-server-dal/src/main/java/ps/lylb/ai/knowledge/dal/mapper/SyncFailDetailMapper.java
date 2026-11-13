package ps.lylb.ai.knowledge.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.knowledge.dal.dataobject.SyncFailDetailDO;

@Mapper
public interface SyncFailDetailMapper extends BaseMapper<SyncFailDetailDO> {

    /**
     * 分页查询某条同步记录的失败明细
     */
    IPage<SyncFailDetailDO> selectPageByRecordId(Page<SyncFailDetailDO> page,
                                                   @Param("recordId") Long recordId);

    /**
     * 物理删除某知识库所有同步记录的失败明细（子查询按 record_id 关联，须在删除同步记录之前调用）
     */
    @Delete("DELETE FROM ews_ai_sync_fail_detail WHERE record_id IN (SELECT id FROM ews_ai_knowledge_sync_record WHERE dataset_id = #{datasetId})")
    int hardDeleteByDatasetId(@Param("datasetId") String datasetId);
}
