package ps.lylb.ai.gateway.model.response;

import lombok.Data;

import java.util.List;

/**
 * Gateway 通用分页响应
 */
@Data
public class GatewayPageResponse<T> {

    private Long total;

    private List<T> list;

    public static <T> GatewayPageResponse<T> of(Long total, List<T> list) {
        GatewayPageResponse<T> response = new GatewayPageResponse<>();
        response.setTotal(total);
        response.setList(list);
        return response;
    }
}
