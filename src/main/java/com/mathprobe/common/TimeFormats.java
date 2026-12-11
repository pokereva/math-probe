package com.mathprobe.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 时间展示工具。
 *
 * <p>接口层统一输出 {@code yyyy-MM-dd HH:mm}，前端无需再做时区与格式换算；
 * 空值原样返回 null，让前端决定"进行中"之类的占位文案。</p>
 *
 * @author mathprobe
 */
public final class TimeFormats {

    /** 统一展示格式。 */
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private TimeFormats() {
    }

    /**
     * 格式化为展示文本。
     *
     * @param time 时间
     * @return 展示文本，入参为空时返回 null
     */
    public static String display(LocalDateTime time) {
        return time == null ? null : time.format(DISPLAY);
    }
}
