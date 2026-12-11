package com.mathprobe.domain.enums;

/**
 * 题型。
 *
 * @author mathprobe
 */
public enum ItemType {

    /** 单选，四选一。 */
    SINGLE("single", "单选题", 0.20),

    /** 填空，答案按数值/表达式等价判定。 */
    FILL("fill", "填空题", 0.0);

    private final String code;
    private final String label;
    private final double defaultGuess;

    ItemType(String code, String label, double defaultGuess) {
        this.code = code;
        this.label = label;
        this.defaultGuess = defaultGuess;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 3PL 猜测参数 c 的默认值：四选一的理论下限为 0.25，考虑干扰项经过设计，取 0.20；填空取 0。
     *
     * @return 默认猜测参数
     */
    public double getDefaultGuess() {
        return defaultGuess;
    }

    /**
     * 按题库中的小写编码解析题型。
     *
     * @param code single / fill
     * @return 题型
     */
    public static ItemType fromCode(String code) {
        for (ItemType type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("unknown item type: " + code);
    }
}
