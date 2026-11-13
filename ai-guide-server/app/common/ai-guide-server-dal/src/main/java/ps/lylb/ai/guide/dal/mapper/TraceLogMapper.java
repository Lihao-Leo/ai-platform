package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.guide.dal.dataobject.TraceLogDO;

@Mapper
public interface TraceLogMapper extends BaseMapper<TraceLogDO> {

    /**
     * 采集查询：按策略过滤 trace 日志（发布阶段数据源）
     */
    IPage<TraceLogDO> selectForCollect(Page<TraceLogDO> page,
                                       @Param("minLatencyMs") Integer minLatencyMs,
                                       @Param("minTurnCount") Integer minTurnCount,
                                       @Param("excludeL0") Boolean excludeL0);
}
