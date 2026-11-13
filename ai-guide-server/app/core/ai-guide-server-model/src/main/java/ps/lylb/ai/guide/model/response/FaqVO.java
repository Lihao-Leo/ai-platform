package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;

/**
 * FAQ VO
 */
@Data
public class FaqVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String question;
    private String answer;
    private String intentCode;
    private String storeCode;
    private Integer hitCount;
    private Long lastHitTime;
    private Integer enabled;
    private Long createTime;
    private Long updateTime;
}
