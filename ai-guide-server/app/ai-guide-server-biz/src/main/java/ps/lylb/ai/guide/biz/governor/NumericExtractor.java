package ps.lylb.ai.guide.biz.governor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 数值抽取器（输出治理的数据基础）
 * 从回复文本中抽取价格类数值："¥259.9 / 259.9元 / 现在只要129.9"→ BigDecimal
 */
@Slf4j
@Component
public class NumericExtractor {

    /** 价格类数值：¥123.9 / ￥123 / 123.9元 / 123元9角（简化为数值+单位元） */
    private static final Pattern PRICE_PATTERN = Pattern.compile("([¥￥]\\s*\\d+(?:\\.\\d+)?)|(\\d+(?:\\.\\d+)?\\s*元)|(\\d+(?:\\.\\d+)?\\s*块)");

    /**
     * 抽取回复中所有价格数值
     */
    public List<BigDecimal> extractPrices(String reply) {
        List<BigDecimal> prices = new ArrayList<>();
        if (reply == null || reply.isEmpty()) {
            return prices;
        }
        Matcher matcher = PRICE_PATTERN.matcher(reply);
        while (matcher.find()) {
            String token = matcher.group();
            String digits = token.replaceAll("[^0-9.]", "");
            if (digits.isEmpty() || ".".equals(digits)) {
                continue;
            }
            try {
                prices.add(new BigDecimal(digits).stripTrailingZeros());
            } catch (NumberFormatException e) {
                log.warn("数值解析失败: {}", token);
            }
        }
        return prices;
    }
}
