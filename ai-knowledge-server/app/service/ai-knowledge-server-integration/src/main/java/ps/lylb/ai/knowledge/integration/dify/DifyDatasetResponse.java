package ps.lylb.ai.knowledge.integration.dify;

import lombok.Data;

import java.io.Serializable;

/**
 * Dify Dataset 响应
 */
@Data
public class DifyDatasetResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String name;
}
