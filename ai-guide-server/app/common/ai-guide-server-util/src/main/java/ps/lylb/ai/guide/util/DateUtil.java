package ps.lylb.ai.guide.util;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 时间工具（Response 日期字段统一用 Long 时间戳）
 */
public final class DateUtil {

    private DateUtil() {}

    /**
     * LocalDateTime → 毫秒时间戳，null 安全
     */
    public static Long toTimestamp(LocalDateTime dateTime) {
        if (dateTime == null) {
            return null;
        }
        return dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
