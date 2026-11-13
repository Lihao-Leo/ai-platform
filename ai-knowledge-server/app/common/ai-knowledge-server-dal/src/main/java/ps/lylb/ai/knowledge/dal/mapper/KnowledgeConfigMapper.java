package ps.lylb.ai.knowledge.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.knowledge.dal.dataobject.KnowledgeConfigDO;

import java.util.List;

@Mapper
public interface KnowledgeConfigMapper extends BaseMapper<KnowledgeConfigDO> {

    /**
     * 分页查询（支持名称模糊搜索、同步状态过滤）
     * XML: mapper/KnowledgeConfigMapper.xml
     */
    IPage<KnowledgeConfigDO> selectPageByCondition(Page<KnowledgeConfigDO> page,
                                                    @Param("datasetName") String datasetName,
                                                    @Param("syncEnabled") Integer syncEnabled);

    /**
     * 查询所有启用同步的配置
     */
    List<KnowledgeConfigDO> selectEnabled();
}
