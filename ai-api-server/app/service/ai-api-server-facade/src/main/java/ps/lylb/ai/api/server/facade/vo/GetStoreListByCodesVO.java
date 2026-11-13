package ps.lylb.ai.api.server.facade.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 按门店号批量查门店信息响应。
 * <p>
 * data 透传自 partner 开放平台 getStoreListByCodes 的 data 数组，
 * 单个门店对象的字段由上游定义，此处不强约定，避免上游变更导致反序列化失败。
 *
 * @author: Leo
 * @date: 2026/7/17
 */
@Data
public class GetStoreListByCodesVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 门店信息列表
     */
    private List<Map<String, Object>> data;
}
