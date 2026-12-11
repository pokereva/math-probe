package com.mathprobe.common;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码。
 *
 * <p>错误码规则遵循《阿里巴巴 Java 开发手册》：5 位，1 位来源字母 + 4 位数字。
 * A 表示用户侧原因，B 表示当前系统原因，C 表示第三方服务原因。编号优先复用附录 3 的既有错误码，
 * 确有缺失时在对应大类下追加（本枚举中标注“新增”的条目属于此类）。</p>
 *
 * <p>错误码本身不直接展示给用户，用户可见文案由 {@link #userTip} 承载。</p>
 *
 * @author mathprobe
 */
public enum ErrorCode {

    /** 一切正常。 */
    SUCCESS("00000", HttpStatus.OK, "success", "操作成功"),

    /** 用户请求参数缺失。对应手册附 3 A0410。 */
    PARAM_REQUIRED("A0410", HttpStatus.BAD_REQUEST, "required parameter is missing", "请求参数不完整，请补充后再试"),

    /** 用户输入无效。对应手册附 3 A0402。 */
    PARAM_INVALID("A0402", HttpStatus.BAD_REQUEST, "invalid user input", "输入内容不合法，请检查后重试"),

    /** 用户请求参数超出范围。对应手册附 3 A0420。 */
    PARAM_OUT_OF_RANGE("A0420", HttpStatus.BAD_REQUEST, "parameter out of range", "参数超出允许范围，请调整后重试"),

    /** 请求 JSON 解析失败。对应手册附 3 A0427。 */
    JSON_PARSE_FAILED("A0427", HttpStatus.BAD_REQUEST, "request json parse failed", "请求数据格式有误，请刷新页面重试"),

    /** 请求方式不支持。无更贴近的错误码，按手册“错误码”第 10 条使用二级宏观码 A0400。 */
    METHOD_NOT_ALLOWED("A0400", HttpStatus.METHOD_NOT_ALLOWED, "http method not allowed", "请求方式不支持"),

    /** 资源不存在（含静态资源）。使用 A0400 二级宏观码表达“请求不合法”。 */
    RESOURCE_NOT_FOUND("A0400", HttpStatus.NOT_FOUND, "resource not found", "请求的资源不存在"),

    /** 访问未授权。对应手册附 3 A0301。 */
    ACCESS_DENIED("A0301", HttpStatus.FORBIDDEN, "access unauthorized", "无权访问该测评记录，请使用发起测评的设备打开"),

    /** 请求次数超出限制。对应手册附 3 A0501。 */
    RATE_LIMITED("A0501", HttpStatus.TOO_MANY_REQUESTS, "request frequency exceeds limit", "请求过于频繁，请稍后再试"),

    /** 测评会话不存在。新增：归入 A0600 用户资源异常大类。 */
    SESSION_NOT_FOUND("A0611", HttpStatus.NOT_FOUND, "assessment session not found", "测评记录不存在或已被清理，请重新开始"),

    /** 测评会话已结束。新增：归入 A0600 用户资源异常大类。 */
    SESSION_FINISHED("A0612", HttpStatus.CONFLICT, "assessment session already finished", "本次测评已结束，请查看测评报告"),

    /** 作答超时或提交已过期题目。新增：归入 A0600 用户资源异常大类。 */
    ITEM_STALE("A0613", HttpStatus.CONFLICT, "answer submitted for a stale item", "该题已过期，请重试当前题目"),

    /** 系统执行出错。对应手册附 3 B0001。 */
    SYSTEM_ERROR("B0001", HttpStatus.INTERNAL_SERVER_ERROR, "system error", "系统开小差了，请稍后重试"),

    /** 系统功能降级（未配置 AI 能力时由业务自行降级，不使用本码作为错误）。对应手册附 3 B0220。 */
    DEGRADED("B0220", HttpStatus.SERVICE_UNAVAILABLE, "system degraded", "服务暂时不可用，请稍后重试"),

    /** 调用第三方服务出错。对应手册附 3 C0001。 */
    THIRD_PARTY_ERROR("C0001", HttpStatus.BAD_GATEWAY, "third party service error", "智能分析服务暂时不可用，已切换为本地分析"),

    /** 第三方系统执行超时。对应手册附 3 C0200。 */
    THIRD_PARTY_TIMEOUT("C0200", HttpStatus.GATEWAY_TIMEOUT, "third party service timeout", "智能分析服务响应超时，请稍后重试");

    private final String code;
    private final HttpStatus httpStatus;
    private final String message;
    private final String userTip;

    ErrorCode(String code, HttpStatus httpStatus, String message, String userTip) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
        this.userTip = userTip;
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }

    public String getUserTip() {
        return userTip;
    }
}
