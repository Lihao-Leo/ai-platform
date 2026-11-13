package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.guide.dal.dataobject.DegradeTemplateDO;
import ps.lylb.ai.guide.model.request.admin.DegradeTemplatePageRequest;

import java.util.List;

@Mapper
public interface DegradeTemplateMapper extends BaseMapper<DegradeTemplateDO> {

    /**
     * 查询全部启用的模板（规则缓存全量加载）
     */
    List<DegradeTemplateDO> selectEnabled();

    /**
     * 分页查询
     */
    IPage<DegradeTemplateDO> selectPageByCondition(Page<DegradeTemplateDO> page,
                                                   @Param("request") DegradeTemplatePageRequest request);
}
