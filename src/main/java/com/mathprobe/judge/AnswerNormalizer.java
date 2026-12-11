package com.mathprobe.judge;

import java.util.Locale;

/**
 * 答案归一化：全角转半角、去空白、统一数学符号、剥离"答案：/x="前缀与单位。
 *
 * <p>学生的输入永远不会和题库完全一致——把噪声清掉，判定才有意义。</p>
 *
 * @author mathprobe
 */
public final class AnswerNormalizer {

    private static final char FULL_WIDTH_START = '\uFF01';
    private static final char FULL_WIDTH_END = '\uFF5E';

    private AnswerNormalizer() {
    }

    /**
     * 归一化填空答案。
     *
     * @param raw 原始输入
     * @return 归一化文本
     */
    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = toHalfWidth(raw.charAt(i));
            if (c == ' ' || c == '\u3000' || c == '\t' || c == '\n' || c == '\r') {
                continue;
            }
            switch (c) {
                case '×', '✕', '✖', '·', '∙' -> sb.append('*');
                case '÷', '∕' -> sb.append('/');
                case '−', '–', '—', '﹣' -> sb.append('-');
                case '＝' -> sb.append('=');
                case '，', '、' -> sb.append(',');
                default -> sb.append(c);
            }
        }
        String s = sb.toString();
        s = s.replaceAll("^(答案|答|结果)[:：]?", "");
        s = s.replaceAll("^[xXyY][=]", "");
        s = s.replace("≈", "");
        s = s.replace(",", "");
        s = s.replaceAll("[。．.;；，,、]$", "");
        // 纯中文答案（如"二分之一"）保留原样，否则去掉尾部单位（如"12个"→"12"）。
        if (!s.matches("[\\u4e00-\\u9fa5]+")) {
            s = s.replaceAll("[\\u4e00-\\u9fa5]+$", "");
        }
        return s.toLowerCase(Locale.ROOT);
    }

    /**
     * 归一化选择题作答：前端传选项键，也兼容直接传选项文本。
     *
     * @param raw 原始输入
     * @return 选项键或归一化后的文本
     */
    public static String normalizeChoice(String raw) {
        String normalized = normalize(raw);
        if (normalized.isEmpty()) {
            return normalized;
        }
        char first = normalized.charAt(0);
        if (first >= 'a' && first <= 'd' && normalized.length() == 1) {
            return String.valueOf(Character.toUpperCase(first));
        }
        return normalized;
    }

    /**
     * 全角字符转半角。
     *
     * @param c 字符
     * @return 半角字符
     */
    public static char toHalfWidth(char c) {
        if (c >= FULL_WIDTH_START && c <= FULL_WIDTH_END) {
            return (char) (c - 0xFEE0);
        }
        if (c == '\u3000') {
            return ' ';
        }
        return c;
    }
}
