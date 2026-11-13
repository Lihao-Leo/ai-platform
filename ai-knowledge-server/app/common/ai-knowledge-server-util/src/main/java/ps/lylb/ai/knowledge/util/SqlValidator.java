package ps.lylb.ai.knowledge.util;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * SQL 安全校验工具：只允许 SELECT 查询
 */
public final class SqlValidator {

    private SqlValidator() {}

    private static final Pattern SELECT_PATTERN = Pattern.compile(
            "^\\s*SELECT\\s", Pattern.CASE_INSENSITIVE);

    private static final List<String> DANGEROUS_KEYWORDS = Arrays.asList(
            "INSERT", "UPDATE", "DELETE", "DROP", "ALTER", "CREATE",
            "TRUNCATE", "EXEC", "EXECUTE", "GRANT", "REVOKE", "MERGE"
    );

    /**
     * 校验 SQL 是否为安全的 SELECT 语句
     *
     * @param sql 待校验的 SQL
     * @throws BusinessException 如果 SQL 不合法
     */
    public static void validateSelectOnly(String sql) {
        if (sql == null || sql.trim().isEmpty()) {
            throw new BusinessException("查询SQL不能为空");
        }
        String trimmed = sql.trim();
        // 必须以 SELECT 开头
        if (!SELECT_PATTERN.matcher(trimmed).find()) {
            throw new BusinessException("仅允许SELECT查询语句");
        }
        // 去掉字符串字面量后再检测危险关键字，避免误判字段内容
        String noStringLiterals = trimmed.replaceAll("'[^']*'", "''");
        String upper = noStringLiterals.toUpperCase();
        for (String keyword : DANGEROUS_KEYWORDS) {
            // 匹配独立关键字（前后为非字母字符）
            if (Pattern.compile("(?<![A-Z])" + keyword + "(?![A-Z])").matcher(upper).find()) {
                throw new BusinessException("SQL中包含不允许的关键字: " + keyword);
            }
        }
    }
}
