package ps.lylb.ai.knowledge.integration.dify;

import com.alibaba.fastjson.annotation.JSONField;
import lombok.Data;

import java.io.Serializable;

/**
 * Dify 文档元数据（运营手改保护：updated_at 与本地 last_sync_time 对比）
 */
@Data
public class DifyDocumentMeta implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 文档ID */
    private String id;

    /** 文档名称 */
    private String name;

    /** 最近更新时间（epoch 秒，Dify 返回 updated_at） */
    @JSONField(name = "updated_at")
    private Long updatedAt;
}
