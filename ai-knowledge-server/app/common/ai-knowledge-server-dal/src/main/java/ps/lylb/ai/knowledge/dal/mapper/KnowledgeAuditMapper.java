package ps.lylb.ai.knowledge.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import ps.lylb.ai.knowledge.dal.dataobject.KnowledgeAuditDO;

@Mapper
public interface KnowledgeAuditMapper extends BaseMapper<KnowledgeAuditDO> {
}
