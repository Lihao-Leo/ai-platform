package ps.lylb.ai.knowledge.util;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 分页响应
 */
@Data
public class PageResponse<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    private long total;
    private List<T> list;

    public static <T> PageResponse<T> of(long total, List<T> list) {
        PageResponse<T> page = new PageResponse<>();
        page.setTotal(total);
        page.setList(list);
        return page;
    }
}
