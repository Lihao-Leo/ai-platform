package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;

/**
 * 敏感词 VO
 */
@Data
public class SensitiveWordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String word;
    private String category;
    private Integer enabled;
    private String remark;
    private Long createTime;
    private Long updateTime;
}
