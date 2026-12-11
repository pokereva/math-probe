package com.mathprobe.domain.enums;

/**
 * 测评会话状态。
 *
 * @author mathprobe
 */
public enum SessionStatus {

    /** 作答中。 */
    IN_PROGRESS("IN_PROGRESS"),

    /** 已完成，可出报告。 */
    FINISHED("FINISHED"),

    /** 长时间未继续，由清理任务关闭。 */
    ABANDONED("ABANDONED");

    private final String code;

    SessionStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    /**
     * 解析状态编码。
     *
     * @param code 状态编码
     * @return 状态
     */
    public static SessionStatus fromCode(String code) {
        for (SessionStatus status : values()) {
            if (status.code.equals(code)) {
                return status;
            }
        }
        throw new IllegalArgumentException("unknown session status: " + code);
    }
}
