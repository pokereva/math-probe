package com.mathprobe.psychometric;

import com.mathprobe.config.AssessmentProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * EAP（期望后验）能力估计器。
 *
 * <p>为什么用 EAP 而不是 MLE：本系统单场题量 10~28，MLE 在"全对/全错"时会发散到无穷，且不支持先验。
 * EAP 在 θ 网格上做贝叶斯更新，天然稳定、可给出标准差，还顺带得到年级定位需要的完整后验。</p>
 *
 * @author mathprobe
 */
@Component
public class AbilityEstimator {

    private final double[] grid;
    private final double priorSigma;
    private final double thetaMin;
    private final double thetaMax;

    public AbilityEstimator(AssessmentProperties props) {
        this.thetaMin = props.getThetaMin();
        this.thetaMax = props.getThetaMax();
        this.priorSigma = props.getPriorSigma();
        double step = props.getThetaGridStep();
        int size = (int) Math.round((thetaMax - thetaMin) / step) + 1;
        this.grid = new double[size];
        for (int i = 0; i < size; i++) {
            grid[i] = thetaMin + i * step;
        }
    }

    /**
     * 网格点。
     *
     * @return θ 网格
     */
    public double[] getGrid() {
        return grid;
    }

    /**
     * 初始先验。
     *
     * @param mean 先验均值
     * @return 先验状态
     */
    public AbilityState prior(double mean) {
        return prior(mean, priorSigma);
    }

    /**
     * 初始先验（自定义先验标准差）。
     *
     * @param mean  先验均值
     * @param sigma 先验标准差
     * @return 先验状态
     */
    public AbilityState prior(double mean, double sigma) {
        return AbilityState.prior(grid, Stats.clamp(mean, thetaMin, thetaMax), sigma);
    }

    /**
     * 基于全部证据做 EAP 估计。已有估计时把它的后验作为新一轮先验，实现"增量更新"，与一次性
     * 重算全部证据在数学上等价（对数似然可加）。
     *
     * @param evidences  全部作答证据（按作答顺序）
     * @param priorMean  先验均值
     * @return 估计状态
     */
    public AbilityState estimate(List<AnswerEvidence> evidences, double priorMean) {
        return estimate(evidences, priorMean, priorSigma);
    }

    /**
     * 基于全部证据做 EAP 估计（自定义先验标准差）。
     *
     * @param evidences 全部作答证据（按作答顺序）
     * @param priorMean 先验均值
     * @param priorSd   先验标准差
     * @return 估计状态
     */
    public AbilityState estimate(List<AnswerEvidence> evidences, double priorMean, double priorSd) {
        return estimateFrom(AbilityState.prior(grid, Stats.clamp(priorMean, thetaMin, thetaMax), priorSd),
                evidences);
    }

    /**
     * 以给定后验为先验继续更新。
     *
     * @param from      上一轮状态
     * @param evidences 新增证据（可为空）
     * @return 新的估计状态
     */
    public AbilityState estimateFrom(AbilityState from, List<AnswerEvidence> evidences) {
        int n = grid.length;
        double[] logPosterior = new double[n];
        double[] base = from.copyPosterior();
        for (int i = 0; i < n; i++) {
            logPosterior[i] = Math.log(Math.max(base[i], 1e-300));
        }
        for (AnswerEvidence evidence : evidences) {
            for (int i = 0; i < n; i++) {
                double p = Irt.probability(grid[i], evidence.discrimination(), evidence.difficulty(),
                        evidence.guessing());
                logPosterior[i] += Math.log(evidence.correct() ? p : 1.0 - p);
            }
        }
        double max = Double.NEGATIVE_INFINITY;
        for (double v : logPosterior) {
            if (v > max) {
                max = v;
            }
        }
        double[] posterior = new double[n];
        double total = 0.0;
        for (int i = 0; i < n; i++) {
            posterior[i] = Math.exp(logPosterior[i] - max);
            total += posterior[i];
        }
        if (total <= 0 || !Double.isFinite(total)) {
            // 数值异常时退回先验，保证会话可继续而不是崩溃
            System.arraycopy(base, 0, posterior, 0, n);
            total = 1.0;
        }
        double theta = 0.0;
        for (int i = 0; i < n; i++) {
            posterior[i] /= total;
            theta += grid[i] * posterior[i];
        }
        double variance = 0.0;
        for (int i = 0; i < n; i++) {
            double d = grid[i] - theta;
            variance += d * d * posterior[i];
        }
        double se = Math.sqrt(Math.max(variance, 1e-6));
        return new AbilityState(theta, se, grid, posterior, from.getEvidenceCount() + evidences.size());
    }
}
