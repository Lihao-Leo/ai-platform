package ps.lylb.ai.api.server.web.exception;

import com.google.common.collect.Lists;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ps.lylb.ai.api.server.util.Result;

import javax.validation.ConstraintViolationException;
import java.util.List;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * 处理参数异常
     *
     * @return
     */
//    @ExceptionHandler(value = MethodArgumentNotValidException.class)
//    public ResponseEntity exceptionHandler(MethodArgumentNotValidException e) {
//        List<FieldError> errors = e.getBindingResult().getFieldErrors();
//        String message = errors.stream().map(s -> s.getDefaultMessage()).collect(Collectors.joining(";"));
//        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(message);
//    }

    /**
     * 校验异常处理方法
     */
    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class, BusinessException.class})
    public ResponseEntity handleException(Object e) {
        if (e instanceof BusinessException) {
            BusinessException businessException = (BusinessException) e;
            return Result.fail(HttpStatus.valueOf(businessException.getCode()), businessException.getMessage());
        }
        List<String> errorList = Lists.newArrayList();
        if (e instanceof MethodArgumentNotValidException) {
            MethodArgumentNotValidException methodException = (MethodArgumentNotValidException) e;
            methodException.getBindingResult().getFieldErrors().forEach(error -> errorList.add(error.getDefaultMessage()));
        } else if (e instanceof ConstraintViolationException) {
            ConstraintViolationException constraintException = (ConstraintViolationException) e;
            constraintException.getConstraintViolations().forEach(error -> errorList.add(error.getMessage()));
        }
        return Result.fail(HttpStatus.BAD_REQUEST, errorList);
    }

}