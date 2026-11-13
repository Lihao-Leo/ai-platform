package ps.lylb.ai.guide.model.request;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 导购问答请求（企微后台回调）
 * 经网关 /api/guide/v1/chat → 本服务 /v1/chat
 */
@Data
public class ChatRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 企微消息ID（幂等键） */
    @NotBlank(message = "messageId不能为空")
    @Size(max = 64, message = "messageId长度不能超过64")
    private String messageId;

    /** 会话ID */
    @NotBlank(message = "sessionId不能为空")
    @Size(max = 64, message = "sessionId长度不能超过64")
    private String sessionId;

    /** 导购/终端用户ID */
    @NotBlank(message = "userId不能为空")
    @Size(max = 64, message = "userId长度不能超过64")
    private String userId;

    /** 门店编码（导购所属门店，检索硬过滤依据） */
    @NotBlank(message = "storeCode不能为空")
    @Size(max = 32, message = "storeCode长度不能超过32")
    private String storeCode;

    /** 渠道，默认 WECOM */
    @Size(max = 16, message = "channel长度不能超过16")
    private String channel = "WECOM";

    /** 流量来源：app=线上 eval=评测自产（评测流量带此标记，采样器排除防自污染） */
    @Size(max = 16, message = "source长度不能超过16")
    private String source = "app";

    /** 用户问题（最长500） */
    @NotBlank(message = "content不能为空")
    @Size(max = 500, message = "content长度不能超过500")
    private String content;

    /** 导购点名的 SKU 列表（必核验来源之一） */
    @Size(max = 10, message = "mentionedSkuIds数量不能超过10")
    private List<String> mentionedSkuIds;

    /** 扩展字段（门店名称等上下文） */
    private Map<String, String> extra;
}
