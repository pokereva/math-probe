package com.mathprobe.common;

import java.util.UUID;

/**
 * 客户端标识（匿名设备标识）解析工具。
 *
 * <p>系统不要求登录，用浏览器随机生成的 32 位标识区分"这是谁的历史记录"。它只是弱身份：用于隔离
 * 他人的记录、提供历史列表，不作为安全凭证，所以只做格式收敛，不做加密。</p>
 *
 * @author mathprobe
 */
public final class ClientIds {

    /** 匿名标识。 */
    public static final String ANONYMOUS = "anonymous";

    private static final int MAX_LENGTH = 64;

    private static final String PATTERN = "[A-Za-z0-9_-]+";

    private ClientIds() {
    }

    /**
     * 归一化客户端标识：去空白、限长；不合法的标识退回匿名。
     *
     * @param raw 原始请求头
     * @return 可用标识
     */
    public static String resolve(String raw) {
        if (raw == null || raw.isBlank()) {
            return ANONYMOUS;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > MAX_LENGTH) {
            trimmed = trimmed.substring(0, MAX_LENGTH);
        }
        if (!trimmed.matches(PATTERN)) {
            return ANONYMOUS;
        }
        return trimmed;
    }

    /**
     * 生成一个新的客户端标识。
     *
     * @return 标识
     */
    public static String newClientId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
