package com.mathprobe.common;

/**
 * 统一返回体。
 *
 * <p>键名统一 lowerCamelCase（手册 前后端规约 第 4 条）。成功时 {@code code} 为 {@code 00000}，
 * 失败时携带错误码、开发者可读的 {@code message} 与用户可读的 {@code userTip}（手册 错误码 第 7 条）。</p>
 *
 * @param <T> 业务数据类型
 * @author mathprobe
 */
public record ApiResponse<T>(String code, String message, String userTip, T data, String traceId) {

    private static final String SUCCESS_CODE = "00000";

    /**
     * 构造成功响应。
     *
     * @param data 业务数据
     * @param <T>  数据类型
     * @return 统一返回体
     */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(SUCCESS_CODE, ErrorCode.SUCCESS.getMessage(),
                ErrorCode.SUCCESS.getUserTip(), data, TraceContext.currentTraceId());
    }

    /**
     * 构造失败响应。
     *
     * @param errorCode 错误码
     * @param message   便于排障的错误描述，不可包含敏感信息
     * @return 统一返回体
     */
    public static ApiResponse<Void> fail(ErrorCode errorCode, String message) {
        return new ApiResponse<>(errorCode.getCode(), message, errorCode.getUserTip(), null,
                TraceContext.currentTraceId());
    }
}
