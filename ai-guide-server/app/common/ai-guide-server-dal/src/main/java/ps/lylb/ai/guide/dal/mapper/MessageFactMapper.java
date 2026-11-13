package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import ps.lylb.ai.guide.dal.dataobject.MessageFactDO;

import java.util.List;

@Mapper
public interface MessageFactMapper extends BaseMapper<MessageFactDO> {

    /**
     * 批量插入事实审计（R4 覆盖率 100%，单请求一次批量写入）
     */
    int batchInsert(@Param("list") List<MessageFactDO> list);
}
