package com.mathprobe.domain.enums;

/**
 * 难度档位，把“年级内难易”换算成 IRT 难度参数 b 的偏移量与区分度 a。
 *
 * <p>题目难度不再由作者凭感觉填绝对值，而是：b = 年级平均水平 + 档位偏移。这样 12 个年级共享同一把
 * θ 标尺，任何一题都能和另一个年级的题直接比较（手册分层思想：数据与算法解耦）。</p>
 *
 * @author mathprobe
 */
public enum DifficultyLevel {

    /** 基础题：本年级学生普遍能做对。 */
    EASY("easy", "基础", -0.90, 0.85),

    /** 标准题：本年级中等水平学生的区分点。 */
    MEDIUM("medium", "标准", -0.25, 1.25),

    /** 拔高题：本年级上等水平学生的区分点。 */
    HARD("hard", "拔高", 0.60, 1.55);

    private final String code;
    private final String label;
    private final double difficultyOffset;
    private final double discrimination;

    DifficultyLevel(String code, String label, double difficultyOffset, double discrimination) {
        this.code = code;
        this.label = label;
        this.difficultyOffset = difficultyOffset;
        this.discrimination = discrimination;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public double getDifficultyOffset() {
        return difficultyOffset;
    }

    public double getDiscrimination() {
        return discrimination;
    }

    /**
     * 解析难度档位。
     *
     * @param code easy / medium / hard
     * @return 难度档位
     */
    public static DifficultyLevel fromCode(String code) {
        for (DifficultyLevel level : values()) {
            if (level.code.equalsIgnoreCase(code)) {
                return level;
            }
        }
        throw new IllegalArgumentException("unknown difficulty level: " + code);
    }
}
