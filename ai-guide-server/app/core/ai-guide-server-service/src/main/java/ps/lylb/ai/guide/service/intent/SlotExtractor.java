package ps.lylb.ai.guide.service.intent;

import ps.lylb.ai.guide.model.intent.SlotResult;

/**
 * 槽位抽取服务（L2：规则+词典，零 LLM）
 * 槽位：品类/功效/价格带/人群/点名SKU/品牌
 */
public interface SlotExtractor {

    /**
     * 槽位抽取
     *
     * @param content 用户问题
     * @param mentionedSkuIds 导购点名 SKU（请求透传）
     * @return 槽位结果
     */
    SlotResult extract(String content, java.util.List<String> mentionedSkuIds);
}
