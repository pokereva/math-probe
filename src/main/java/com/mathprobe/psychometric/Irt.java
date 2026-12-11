package com.mathprobe.psychometric;

/**
 * 三参数逻辑斯蒂模型（3PL）。
 *
 * <p>P(θ) = c + (1-c) / (1 + e^(-a(θ-b)))，其中 a 区分度、b 难度、c 猜测参数。<br>
 * 单选用 c=0.20（四个干扰项经过设计，纯猜测略低于 0.25），填空用 c=0。</p>
 *
 * @author mathprobe
 */
public final class Irt {

    /** 概率下限，避免 log(0)。 */
    private static final double PROB_FLOOR = 1e-6;

    private Irt() {
    }

    /**
     * 作答正确概率。
     *
     * @param theta 能力
     * @param a     区分度
     * @param b     难度
     * @param c     猜测参数
     * @return 正确概率
     */
    public static double probability(double theta, double a, double b, double c) {
        double z = a * (theta - b);
        double logistic = 1.0 / (1.0 + Math.exp(-z));
        double p = c + (1.0 - c) * logistic;
        return Math.min(1.0 - PROB_FLOOR, Math.max(PROB_FLOOR, p));
    }

    /**
     * 项目信息量 I(θ) = a²(1-c)σ²(1-σ) / P，σ 为 logistic 部分。
     *
     * @param theta 能力
     * @param a     区分度
     * @param b     难度
     * @param c     猜测参数
     * @return 信息量，恒为非负
     */
    public static double information(double theta, double a, double b, double c) {
        double z = a * (theta - b);
        double sigma = 1.0 / (1.0 + Math.exp(-z));
        double p = c + (1.0 - c) * sigma;
        if (p <= 0) {
            return 0.0;
        }
        return a * a * (1.0 - c) * sigma * sigma * (1.0 - sigma) / p;
    }

    /**
     * 标准误：SE = 1 / sqrt(Σ I)。
     *
     * @param information 信息量合计
     * @return 标准误
     */
    public static double standardErrorOf(double information) {
        if (information <= 1e-9) {
            return 99.0;
        }
        return 1.0 / Math.sqrt(information);
    }
}
