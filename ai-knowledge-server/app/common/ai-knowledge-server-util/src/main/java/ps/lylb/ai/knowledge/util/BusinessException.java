package ps.lylb.ai.knowledge.util;

import lombok.Getter;

/**
 * 业务异常
 * Service/Biz 层抛出此异常，由 GlobalExceptionHandler 统一捕获转换
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(String message) {
        this(400, message);
    }
}
