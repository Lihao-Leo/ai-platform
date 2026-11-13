package ps.lylb.ai.knowledge.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.knowledge.dal.dataobject.SyncRecordDO;

@Mapper
public interface SyncRecordMapper extends BaseMapper<SyncRecordDO> {

    /**
     * 查询指定dataset下正在运行的同步记录
     */
    SyncRecordDO selectRunningByDatasetId(@Param("datasetId") String datasetId);

    /**
     * 分页查询同步记录（按日期倒序）
     */
    IPage<SyncRecordDO> selectPageByCondition(Page<SyncRecordDO> page,
                                               @Param("datasetName") String datasetName,
                                               @Param("status") String status);

    /**
     * 物理删除某知识库的所有同步记录（重置场景用）
     */
    @Delete("DELETE FROM ews_ai_knowledge_sync_record WHERE dataset_id = #{datasetId}")
    int hardDeleteByDatasetId(@Param("datasetId") String datasetId);
}
