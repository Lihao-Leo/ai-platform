package ps.lylb.ai.knowledge.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.knowledge.dal.dataobject.ChunkMappingDO;

import java.util.List;

@Mapper
public interface ChunkMappingMapper extends BaseMapper<ChunkMappingDO> {

    /**
     * 查询某文档映射下的全部块
     */
    List<ChunkMappingDO> selectByMappingId(@Param("mappingId") Long mappingId);

    /**
     * 查询某配置下全部块（Milvus 发布/对账用）
     */
    List<ChunkMappingDO> selectSyncedByConfigId(@Param("configId") Long configId);
}
