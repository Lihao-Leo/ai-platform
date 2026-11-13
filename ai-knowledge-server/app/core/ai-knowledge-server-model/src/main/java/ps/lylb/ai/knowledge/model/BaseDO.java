package ps.lylb.ai.knowledge.model;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 数据库实体基类
 * 所有 DO 实体继承此类，统一通用字段
 */
@Data
public class BaseDO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private String createBy;
    private String updateBy;
}
