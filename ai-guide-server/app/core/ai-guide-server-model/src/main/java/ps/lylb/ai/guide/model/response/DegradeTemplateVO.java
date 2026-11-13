package ps.lylb.ai.guide.model.response;

import lombok.Data;

import java.io.Serializable;

/**
 * 降级模板 VO
 */
@Data
public class DegradeTemplateVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String templateCode;
    private String templateName;
    private String scene;
    private String content;
    private Integer locked;
    private Integer enabled;
    private String remark;
    private Long createTime;
    private Long updateTime;
}
