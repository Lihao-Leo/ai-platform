package ps.lylb.ai.api.server.facade.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import java.io.Serializable;
import java.util.List;

/**
 * 按门店号批量查门店信息请求
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Data
public class GetStoreListByCodesDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 门店编号列表
     */
    @NotEmpty(message = "storeNos不能为空")
    private List<String> storeNos;
}
