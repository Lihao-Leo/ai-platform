package ps.lylb.ai.guide.service.intent.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ps.lylb.ai.guide.model.intent.SlotResult;
import ps.lylb.ai.guide.service.intent.SlotExtractor;

import java.math.BigDecimal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 槽位抽取服务实现（纯正则+词典，P95 <10ms）
 * 词典起步版：品类/功效/人群词典内置常量，后续可迁移配置表（变更分级 L1）
 */
@Slf4j
@Service
public class SlotExtractorImpl implements SlotExtractor {

    /** 品类词典 */
    private static final String[] CATEGORIES = {
            "面霜", "精华", "防晒", "洗面奶", "洁面", "乳液", "爽肤水", "化妆水", "面膜",
            "洗发水", "护发素", "沐浴露", "身体乳", "牙膏", "口红", "粉底", "眼霜", "香水",
            "纸尿裤", "婴儿车", "奶瓶", "维生素", "保健品"
    };

    /** 功效词典 */
    private static final String[] EFFICACIES = {
            "保湿", "美白", "控油", "抗皱", "抗老", "紧致", "祛斑", "淡斑", "修护", "舒缓",
            "去屑", "防脱", "防晒", "补水", "提亮", "祛痘"
    };

    /** 人群词典 */
    private static final String[] AUDIENCES = {
            "敏感肌", "油皮", "干皮", "混合皮", "孕妇", "哺乳期", "婴幼儿", "儿童", "男士", "学生"
    };

    /** 品牌词典（起步样例，后续由数仓主数据构建） */
    private static final String[] BRANDS = {
            "澜雪", "皓研", "岚悦", "澄研", "芸芝", "泊蕊", "素漾", "泉研", "康芙"
    };

    /** 价格带："100-300元" / "300以内" / "500以上" / "100到200" */
    private static final Pattern PRICE_RANGE = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*[-~到]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:元|块)");
    private static final Pattern PRICE_MAX = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:元|块)?以内");
    private static final Pattern PRICE_MIN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:元|块)?以上");

    /** SKU ID：字母开头+数字（如 P001/A001） */
    private static final Pattern SKU_PATTERN = Pattern.compile("\\b([A-Za-z]{1,4}\\d{2,10})\\b");

    @Override
    public SlotResult extract(String content, List<String> mentionedSkuIds) {
        SlotResult slots = new SlotResult();
        if (content == null || content.isEmpty()) {
            slots.setSkuIds(mentionedSkuIds == null ? slots.getSkuIds() : mentionedSkuIds);
            return slots;
        }
        for (String category : CATEGORIES) {
            if (content.contains(category)) {
                slots.setCategory(category);
                break;
            }
        }
        for (String effect : EFFICACIES) {
            if (content.contains(effect)) {
                slots.setEfficacy(effect);
                break;
            }
        }
        for (String audience : AUDIENCES) {
            if (content.contains(audience)) {
                slots.setAudience(audience);
                break;
            }
        }
        for (String brand : BRANDS) {
            if (content.toLowerCase().contains(brand.toLowerCase())) {
                slots.setBrand(brand);
                break;
            }
        }
        Matcher range = PRICE_RANGE.matcher(content);
        if (range.find()) {
            slots.setPriceMin(new BigDecimal(range.group(1)));
            slots.setPriceMax(new BigDecimal(range.group(2)));
        } else {
            Matcher max = PRICE_MAX.matcher(content);
            if (max.find()) {
                slots.setPriceMax(new BigDecimal(max.group(1)));
            }
            Matcher min = PRICE_MIN.matcher(content);
            if (min.find()) {
                slots.setPriceMin(new BigDecimal(min.group(1)));
            }
        }
        // 点名 SKU：请求透传 + 文本抽取合并
        if (mentionedSkuIds != null && !mentionedSkuIds.isEmpty()) {
            slots.getSkuIds().addAll(mentionedSkuIds);
        }
        Matcher skuMatcher = SKU_PATTERN.matcher(content);
        while (skuMatcher.find()) {
            String sku = skuMatcher.group(1);
            if (!slots.getSkuIds().contains(sku)) {
                slots.getSkuIds().add(sku);
            }
        }
        log.debug("槽位抽取: category={}, efficacy={}, audience={}, brand={}, price=[{},{}], skuIds={}",
                slots.getCategory(), slots.getEfficacy(), slots.getAudience(), slots.getBrand(),
                slots.getPriceMin(), slots.getPriceMax(), slots.getSkuIds());
        return slots;
    }
}
