package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.guide.dal.dataobject.FaqCacheDO;
import ps.lylb.ai.guide.model.request.admin.FaqPageRequest;

import java.util.List;

@Mapper
public interface FaqCacheMapper extends BaseMapper<FaqCacheDO> {

    /**
     * 按 hash 查询启用的 FAQ（优先本门店，其次全门店通用）
     */
    List<FaqCacheDO> selectEnabledByHash(@Param("questionHash") String questionHash,
                                         @Param("storeCode") String storeCode);

    /**
     * 查询全部启用的 FAQ（规则缓存全量加载，FAQ 量级可控）
     */
    List<FaqCacheDO> selectEnabled();

    /**
     * 分页查询
     */
    IPage<FaqCacheDO> selectPageByCondition(Page<FaqCacheDO> page,
                                            @Param("request") FaqPageRequest request);

    /**
     * 命中计数 +1（异步，不阻塞主链路）
     */
    int increaseHitCount(@Param("id") Long id);
}
