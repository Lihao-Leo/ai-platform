package ps.lylb.ai.guide.util;

import cn.hutool.crypto.SecureUtil;

/**
 * 摘要工具
 */
public final class DigestUtil {

    private DigestUtil() {}

    /**
     * MD5 摘要（32位小写，UTF-8）
     */
    public static String md5(String content) {
        return SecureUtil.md5(content);
    }
}
