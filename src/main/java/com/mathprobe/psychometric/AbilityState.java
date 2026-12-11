package com.mathprobe.psychometric;

import java.util.Arrays;

/**
 * 能力估计结果：点估计 + 标准误 + 完整后验分布。
 *
 * <p>保留后验是为了让"年级定位"也能给出分布与置信区间，而不是只报一个点。</p>
 *
 * @author mathprobe
 */
public final class AbilityState {

    private final double theta;
    private final double standardError;
    private final double[] grid;
    private final double[] posterior;
    private final int evidenceCount;

    public AbilityState(double theta, double standardError, double[] grid, double[] posterior,
                        int evidenceCount) {
        this.theta = theta;
        this.standardError = standardError;
        this.grid = grid;
        this.posterior = posterior;
        this.evidenceCount = evidenceCount;
    }

    /**
     * 由先验正态分布构造初始状态。
     *
     * @param grid   θ 网格
     * @param mean   先验均值
     * @param sigma  先验标准差
     * @return 状态
     */
    public static AbilityState prior(double[] grid, double mean, double sigma) {
        double[] posterior = new double[grid.length];
        double total = 0.0;
        for (int i = 0; i < grid.length; i++) {
            double z = (grid[i] - mean) / sigma;
            posterior[i] = Stats.normalPdf(z);
            total += posterior[i];
        }
        for (int i = 0; i < posterior.length; i++) {
            posterior[i] /= total;
        }
        return new AbilityState(mean, sigma, grid, posterior, 0);
    }

    public double getTheta() {
        return theta;
    }

    public double getStandardError() {
        return standardError;
    }

    public double[] getGrid() {
        return grid;
    }

    public double[] getPosterior() {
        return posterior;
    }

    public int getEvidenceCount() {
        return evidenceCount;
    }

    /**
     * 复制一份后验，避免调用方意外修改共享数组。
     *
     * @return 后验副本
     */
    public double[] copyPosterior() {
        return Arrays.copyOf(posterior, posterior.length);
    }
}
