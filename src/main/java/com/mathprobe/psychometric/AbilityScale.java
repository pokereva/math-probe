package com.mathprobe.psychometric;

/**
 * 能力—年级标尺：把 12 个年级映射到同一条 θ 轴。
 *
 * <p>年级 g 的平均能力 μ(g) = -2.60 + (g-1)×0.42，标准差 0.75。含义：同一届学生内部差异（0.75）
 * 大于相邻年级的均值差（0.42），这正是"跨年级掉队/超前"能被识别的空间。题目难度以 μ(g) 为锚点
 * 加档位偏移，因此不同年级的题共享同一把尺子。</p>
 *
 * @author mathprobe
 */
public final class AbilityScale {

    /** 一年级平均能力。 */
    public static final double GRADE_MEAN_BASE = -2.60;

    /** 相邻年级平均能力差。 */
    public static final double GRADE_MEAN_STEP = 0.42;

    /** 年级内部标准差。 */
    public static final double GRADE_SPREAD = 0.75;

    /** 最小年级。 */
    public static final int MIN_GRADE = 1;

    /** 最大年级。 */
    public static final int MAX_GRADE = 12;

    private static final String[] GRADE_NAMES = {
        "", "一年级", "二年级", "三年级", "四年级", "五年级", "六年级",
        "初一", "初二", "初三", "高一", "高二", "高三"
    };

    private AbilityScale() {
    }

    /**
     * 年级平均能力。
     *
     * @param grade 年级 1-12（超出范围自动截断）
     * @return θ 均值
     */
    public static double meanOfGrade(int grade) {
        int g = Math.max(MIN_GRADE, Math.min(MAX_GRADE, grade));
        return GRADE_MEAN_BASE + (g - MIN_GRADE) * GRADE_MEAN_STEP;
    }

    /**
     * 由能力值反推连续年级数（均值归一到年级），仅用于选题与展示，不做最终结论。
     *
     * @param theta 能力值
     * @return 连续年级，如 7.35
     */
    public static double continuousGradeOf(double theta) {
        return (theta - GRADE_MEAN_BASE) / GRADE_MEAN_STEP + MIN_GRADE;
    }

    /**
     * 年级名称。
     *
     * @param grade 年级
     * @return 名称
     */
    public static String gradeName(int grade) {
        if (grade < MIN_GRADE) {
            return "学前";
        }
        if (grade > MAX_GRADE) {
            return "大学以上";
        }
        return GRADE_NAMES[grade];
    }

    /**
     * 学段名称。
     *
     * @param grade 年级
     * @return 小学 / 初中 / 高中
     */
    public static String stageName(int grade) {
        if (grade <= 6) {
            return "小学";
        }
        if (grade <= 9) {
            return "初中";
        }
        return "高中";
    }

    /**
     * 连续年级数 → "初一学期" 文案，如 7.42 → "初一·下学期"。
     *
     * @param continuousGrade 连续年级数
     * @return 带学期的年级文案
     */
    public static String labelOf(double continuousGrade) {
        if (continuousGrade < 1.0) {
            return "学前";
        }
        if (continuousGrade > 12.0) {
            return "高三及以上";
        }
        int base = (int) Math.floor(continuousGrade);
        base = Math.max(MIN_GRADE, Math.min(MAX_GRADE, base));
        double frac = continuousGrade - base;
        return gradeName(base) + "·" + (frac < 0.5 ? "上学期" : "下学期");
    }

    /**
     * 连续年级数取学期。
     *
     * @param continuousGrade 连续年级数
     * @return 上学期 / 下学期
     */
    public static String termOf(double continuousGrade) {
        double frac = continuousGrade - Math.floor(continuousGrade);
        return frac < 0.5 ? "上学期" : "下学期";
    }
}
