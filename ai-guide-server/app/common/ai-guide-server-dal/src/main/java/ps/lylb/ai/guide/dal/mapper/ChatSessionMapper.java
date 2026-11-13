package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import ps.lylb.ai.guide.dal.dataobject.ChatSessionDO;

@Mapper
public interface ChatSessionMapper extends BaseMapper<ChatSessionDO> {
}
