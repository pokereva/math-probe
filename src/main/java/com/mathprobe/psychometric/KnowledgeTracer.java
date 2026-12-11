package com.mathprobe.psychometric;

/**
 * 贝叶斯知识追踪（BKT）：对每个知识点单独维护掌握概率。
 *
 * <p>四参数：先验掌握率 prior、学习率 learn（做完一题后掌握度提升）、失误率 slip（掌握了却答错）、
 * 猜测率 guess（没掌握却答对）。答对不一定掌握，答错也不一定没掌握——这正是 BKT 比"对错计数"
 * 更接近真实认知的地方。</p>
 *
 * @author mathprobe
 */
public final class KnowledgeTracer {

    /** 先验掌握率。 */
    public static final double PRIOR = 0.30;

    /** 学习率。 */
    public static final double LEARN = 0.12;

    /** 失误率。 */
    public static final double SLIP = 0.08;

    /** 猜测率。 */
    public static final double GUESS = 0.22;

    private KnowledgeTracer() {
    }

    /**
     * 由先验与一次作答更新掌握概率。
     *
     * @param mastery 作答前的掌握概率
     * @param correct 是否答对
     * @return 作答后的掌握概率
     */
    public static double update(double mastery, boolean correct) {
        double posterior;
        if (correct) {
            double numerator = mastery * (1 - SLIP);
            double denominator = numerator + (1 - mastery) * GUESS;
            posterior = numerator / denominator;
        } else {
            double numerator = mastery * SLIP;
            double denominator = numerator + (1 - mastery) * (1 - GUESS);
            posterior = numerator / denominator;
        }
        return posterior + (1 - posterior) * LEARN;
    }
}
