package com.mathprobe.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;

/**
 * 全局异常处理器。
 *
 * <p>把可预期异常转成统一返回体；未知异常统一按 B0001 返回并记录 error 日志（手册 异常处理 第 4 条）。</p>
 *
 * @author mathprobe
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常，按错误码携带的 HTTP 状态返回。
     *
     * @param ex 业务异常
     * @return 统一返回体
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<Void>> handleBizException(BizException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        if (errorCode.getHttpStatus().is5xxServerError()) {
            LOGGER.error("biz exception, code={}, msg={}", errorCode.getCode(), ex.getMessage(), ex);
        } else {
            LOGGER.warn("biz rejected, code={}, msg={}", errorCode.getCode(), ex.getMessage());
        }
        return build(errorCode, ex.getMessage());
    }

    /**
     * 请求体参数校验失败。
     *
     * @param ex 校验异常
     * @return 统一返回体
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBindException(BindException ex) {
        List<FieldError> errors = ex.getBindingResult().getFieldErrors();
        String detail = errors.isEmpty() ? "unknown field" : errors.get(0).getField() + " " + errors.get(0).getDefaultMessage();
        LOGGER.warn("request validation failed: {}", detail);
        return build(ErrorCode.PARAM_INVALID, detail);
    }

    /**
     * 请求体不是合法 JSON。
     *
     * @param ex 解析异常
     * @return 统一返回体
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnreadable(HttpMessageNotReadableException ex) {
        LOGGER.warn("request body unreadable: {}", ex.getMessage());
        return build(ErrorCode.JSON_PARSE_FAILED, "request body unreadable");
    }

    /**
     * 缺少必填请求参数。
     *
     * @param ex 参数缺失异常
     * @return 统一返回体
     */
    @ExceptionHandler({MissingServletRequestParameterException.class, MissingRequestHeaderException.class})
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(Exception ex) {
        LOGGER.warn("required parameter missing: {}", ex.getMessage());
        return build(ErrorCode.PARAM_REQUIRED, ex.getMessage());
    }

    /**
     * 路径变量类型不匹配。
     *
     * @param ex 类型不匹配异常
     * @return 统一返回体
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        LOGGER.warn("argument type mismatch: {}", ex.getMessage());
        return build(ErrorCode.PARAM_INVALID, "argument type mismatch: " + ex.getName());
    }

    /**
     * HTTP 方法不支持。
     *
     * @param ex 方法不支持异常
     * @return 统一返回体
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        LOGGER.warn("http method not supported: {}", ex.getMessage());
        return build(ErrorCode.METHOD_NOT_ALLOWED, ex.getMessage());
    }

    /**
     * 静态资源或接口地址不存在。
     *
     * @param ex 资源不存在异常
     * @return 统一返回体
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException ex) {
        LOGGER.warn("resource not found: {}", ex.getResourcePath());
        return build(ErrorCode.RESOURCE_NOT_FOUND, "resource not found");
    }

    /**
     * 兜底异常。
     *
     * @param ex 未知异常
     * @return 统一返回体
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnknown(Exception ex) {
        LOGGER.error("unexpected error", ex);
        return build(ErrorCode.SYSTEM_ERROR, ex.getClass().getSimpleName());
    }

    private ResponseEntity<ApiResponse<Void>> build(ErrorCode errorCode, String message) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiResponse.fail(errorCode, message == null ? errorCode.getMessage() : message));
    }

    /**
     * 仅用于单测与前端联调时观察错误码映射。
     *
     * @param code 错误码
     * @return 对应 HTTP 状态
     */
    public static HttpStatus httpStatusOf(ErrorCode code) {
        return code.getHttpStatus();
    }
}
