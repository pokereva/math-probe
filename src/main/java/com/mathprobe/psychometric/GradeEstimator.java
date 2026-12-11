package com.mathprobe.psychometric;

import org.springframework.stereotype.Component;

/**
 * 由能力后验推出年级定位。
 *
 * <p>模型：P(年级 g | 数据) ∝ ∫ P(θ | 数据) · N(θ; μ(g), σ) dθ。这里的 N(θ; μ(g), σ) 是
 * "某年级学生的能力分布"，于是年级定位不是简单地把 θ 除以步长取整，而是带分布的整体判断：
 * 全部答对也不会得出荒谬的"六年级学生等于高三"，只会提高上界并拉宽区间。</p>
 *
 * @author mathprobe
 */
@Component
public class GradeEstimator {

    /** 百分位计算用的年级数。 */
    private static final int GRADE_COUNT = AbilityScale.MAX_GRADE;

    /**
     * 估计年级与区间。
     *
     * @param state 能力状态
     * @return 年级定位
     */
    public GradeEstimate estimate(AbilityState state) {
        double[] grid = state.getGrid();
        double[] posterior = state.getPosterior();
        double[] mass = new double[GRADE_COUNT + 1];
        double total = 0.0;
        for (int g = 1; g <= GRADE_COUNT; g++) {
            double mu = AbilityScale.meanOfGrade(g);
            double sum = 0.0;
            for (int i = 0; i < grid.length; i++) {
                double z = (grid[i] - mu) / AbilityScale.GRADE_SPREAD;
                sum += posterior[i] * Stats.normalPdf(z);
            }
            mass[g] = sum;
            total += sum;
        }
        if (total <= 0) {
            mass[1] = 1.0;
            total = 1.0;
        }
        double expected = 0.0;
        for (int g = 1; g <= GRADE_COUNT; g++) {
            mass[g] /= total;
            expected += g * mass[g];
        }
        double cumulative = 0.0;
        int low = 1;
        int high = GRADE_COUNT;
        boolean lowFound = false;
        for (int g = 1; g <= GRADE_COUNT; g++) {
            cumulative += mass[g];
            if (!lowFound && cumulative >= 0.16) {
                low = g;
                lowFound = true;
            }
            if (cumulative >= 0.84) {
                high = g;
                break;
            }
        }
        double confidence = 0.0;
        for (int g = low; g <= high; g++) {
            confidence += mass[g];
        }
        return new GradeEstimate(expected, low, high, confidence,
                AbilityScale.labelOf(expected), percentileOf(state.getTheta()));
    }

    /**
     * 以 12 个年级等权混合分布为常模，计算百分位。
     *
     * @param theta 能力值
     * @return 百分位 0-100
     */
    public double percentileOf(double theta) {
        double sum = 0.0;
        for (int g = 1; g <= GRADE_COUNT; g++) {
            sum += Stats.normalCdf((theta - AbilityScale.meanOfGrade(g)) / AbilityScale.GRADE_SPREAD);
        }
        return Stats.clamp(sum / GRADE_COUNT * 100.0, 0.1, 99.9);
    }
}
