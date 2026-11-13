package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.guide.dal.dataobject.IntentConfigDO;
import ps.lylb.ai.guide.model.request.admin.IntentConfigPageRequest;

import java.util.List;

@Mapper
public interface IntentConfigMapper extends BaseMapper<IntentConfigDO> {

    /**
     * 查询全部启用的意图配置（规则缓存全量加载）
     */
    List<IntentConfigDO> selectEnabled();

    /**
     * 分页查询（编码/名称模糊、启用过滤）
     */
    IPage<IntentConfigDO> selectPageByCondition(Page<IntentConfigDO> page,
                                                @Param("request") IntentConfigPageRequest request);
}
