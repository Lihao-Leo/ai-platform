package ps.lylb.ai.guide.model.constants;

/**
 * 业务错误码常量
 */
public final class ErrorCodes {

    private ErrorCodes() {}

    public static final int SUCCESS = 200;
    /** 业务/参数错误 */
    public static final int BAD_REQUEST = 400;
    /** 限流 */
    public static final int TOO_MANY_REQUESTS = 429;
    /** 系统错误 */
    public static final int SYSTEM_ERROR = 500;

    /** 敏感词命中拒答 */
    public static final int SENSITIVE_REJECTED = 4001;
    /** 请求处理超时 */
    public static final int DEADLINE_EXCEEDED = 4002;
}
