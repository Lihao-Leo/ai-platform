package ps.lylb.ai.api.server.web.exception;

import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {

    int code;

    public int getCode() {
        return this.code;
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public BusinessException(HttpStatus httpStatus) {
        this(httpStatus, httpStatus.getReasonPhrase());
    }

    public BusinessException(HttpStatus httpStatus, String message) {
        super(message);
        this.code = httpStatus.value();
    }

    public BusinessException(HttpStatus httpStatus, Throwable cause) {
        this(httpStatus, httpStatus.getReasonPhrase(), cause);
    }

    public BusinessException(HttpStatus httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.code = httpStatus.value();
    }

}
