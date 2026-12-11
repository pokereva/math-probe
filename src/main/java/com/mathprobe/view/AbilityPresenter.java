package com.mathprobe.view;

import com.mathprobe.config.AssessmentProperties;
import com.mathprobe.psychometric.AbilityScale;
import com.mathprobe.psychometric.AbilityState;
import com.mathprobe.psychometric.GradeEstimate;
import com.mathprobe.psychometric.GradeEstimator;
import org.springframework.stereotype.Component;

/**
 * 能力视图装配：把内部的能力估计翻译成前端可直接渲染的字段。
 *
 * <p>统一在这里做，是为了保证"测评页实时能力"与"报告页最终能力"用的口径完全一致——
 * 同一个 θ 在两处显示不同的年级，是这类系统最致命的信任问题。</p>
 *
 * @author mathprobe
 */
@Component
public class AbilityPresenter {

    /** 95% 置信区间的正态分位数。 */
    private static final double Z_95 = 1.96;

    private final GradeEstimator gradeEstimator;

    private final AssessmentProperties properties;

    public AbilityPresenter(GradeEstimator gradeEstimator, AssessmentProperties properties) {
        this.gradeEstimator = gradeEstimator;
        this.properties = properties;
    }

    /**
     * 组装能力视图。
     *
     * @param state 能力估计
     * @return 视图
     */
    public Views.AbilityView view(AbilityState state) {
        GradeEstimate estimate = gradeEstimator.estimate(state);
        double theta = state.getTheta();
        double ci = Z_95 * state.getStandardError();
        int grade = clampGrade((int) Math.round(estimate.expectedGrade()));
        // 置信区间必须以“年级”为单位输出：先由 θ±1.96SE 换算成连续年级，再四舍五入，
        // 否则前端会把 θ 值当成年级显示（例如把 -2 显示成“-2 年级”）。
        int ciLow = clampGrade((int) Math.round(AbilityScale.continuousGradeOf(theta - ci)));
        int ciHigh = clampGrade((int) Math.round(AbilityScale.continuousGradeOf(theta + ci)));
        return new Views.AbilityView(round(theta), round(state.getStandardError()),
                round(estimate.expectedGrade()), estimate.label(), AbilityScale.stageName(grade),
                ciLow, ciHigh, round(estimate.confidence()), round1(estimate.percentile()));
    }

    private static int clampGrade(int grade) {
        return Math.max(AbilityScale.MIN_GRADE, Math.min(AbilityScale.MAX_GRADE, grade));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
