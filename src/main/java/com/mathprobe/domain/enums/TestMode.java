package com.mathprobe.domain.enums;

/**
 * 测评模式，决定最大题量与停止阈值。
 *
 * <p>题量上限由配置项覆盖（{@code mathprobe.assessment.*-items}），枚举只负责语义与文案。</p>
 *
 * @author mathprobe
 */
public enum TestMode {

    /** 快速模式，约 12 题。 */
    QUICK("quick", "快速摸底", "12 题左右，先看大致水平", 12, 0.38),

    /** 标准模式，约 20 题。 */
    STANDARD("standard", "标准测评", "20 题左右，误差控制到半个学年", 20, 0.32),

    /** 精准模式，约 28 题。 */
    DEEP("deep", "精准诊断", "28 题左右，给出更细的知识点画像", 28, 0.26);

    private final String code;
    private final String label;
    private final String description;
    private final int defaultMaxItems;
    private final double defaultSeStop;

    TestMode(String code, String label, String description, int defaultMaxItems, double defaultSeStop) {
        this.code = code;
        this.label = label;
        this.description = description;
        this.defaultMaxItems = defaultMaxItems;
        this.defaultSeStop = defaultSeStop;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    public int getDefaultMaxItems() {
        return defaultMaxItems;
    }

    public double getDefaultSeStop() {
        return defaultSeStop;
    }

    /**
     * 解析模式编码，缺省为标准模式。
     *
     * @param code quick / standard / deep
     * @return 测评模式
     */
    public static TestMode fromCode(String code) {
        if (code == null || code.isBlank()) {
            return STANDARD;
        }
        for (TestMode mode : values()) {
            if (mode.code.equalsIgnoreCase(code)) {
                return mode;
            }
        }
        return STANDARD;
    }
}
