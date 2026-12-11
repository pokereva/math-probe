package com.mathprobe.common;

/**
 * 业务异常。
 *
 * <p>用于表达可预期的业务失败（参数、状态、第三方调用等），由全局异常处理器统一转成
 * {@link ApiResponse}。按手册要求不使用裸 {@code RuntimeException} 表达业务语义。</p>
 *
 * @author mathprobe
 */
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BizException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
