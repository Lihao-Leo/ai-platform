package ps.lylb.ai.guide.model.request;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 事实核验请求（L3.5 对内接口）
 * 一次调用承载整批 ID（≥20：候选池 + 点名 + 上一轮复述），超时按 UNKNOWN 不猜测
 */
@Data
public class VerifyRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 待核验 ID 列表（SKU/活动），单次上限50 */
    @NotEmpty(message = "ids不能为空")
    @Size(max = 50, message = "ids单次最多50个")
    private List<String> ids;

    /** 门店编码（门店可售判定依据） */
    @NotBlank(message = "storeCode不能为空")
    @Size(max = 32, message = "storeCode长度不能超过32")
    private String storeCode;

    /** 需要的事实字段，可选：saleStatus/price/stock/activity；为空则核验全部 */
    private List<String> needFields;

    /** 核验超时(ms)，默认250，超时未返回的 ID 按 UNKNOWN 处理 */
    private Integer timeoutMs = 250;
}
