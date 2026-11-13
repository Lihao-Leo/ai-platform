package ps.lylb.ai.guide.model.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 评测用例 DTO（采纳候选时返回）
 */
@Data
public class EvalCaseDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String caseNo;
    private String question;
    private String expectedIntent;
    private String storeCode;
}
