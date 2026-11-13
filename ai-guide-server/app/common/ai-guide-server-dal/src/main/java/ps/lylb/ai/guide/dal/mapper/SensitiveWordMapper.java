package ps.lylb.ai.guide.dal.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import ps.lylb.ai.guide.dal.dataobject.SensitiveWordDO;

import java.util.List;

@Mapper
public interface SensitiveWordMapper extends BaseMapper<SensitiveWordDO> {

    /**
     * 查询全部启用的敏感词（规则缓存全量加载）
     */
    List<SensitiveWordDO> selectEnabled();
}
