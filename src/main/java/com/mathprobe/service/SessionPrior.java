package com.mathprobe.service;

import com.mathprobe.domain.model.AssessmentSession;
import com.mathprobe.psychometric.AbilityScale;
import org.springframework.stereotype.Component;

/**
 * 会话先验：决定"从哪里开始猜"。
 *
 * <p>两级先验——不知道年级时用覆盖全学段的宽先验（σ=1.25，约 3 个年级宽），使探路题更分散；
 * 学生自报起始年级时收窄到 σ=0.95，相当于"大多数题会落在本年级附近"，从而更快命中真实水平。</p>
 *
 * @author mathprobe
 */
@Component
public class SessionPrior {

    /** 未知年级时的先验均值：12 个年级均值的中心。 */
    private static final double UNKNOWN_MEAN =
            (AbilityScale.meanOfGrade(AbilityScale.MIN_GRADE) + AbilityScale.meanOfGrade(AbilityScale.MAX_GRADE))
                    / 2.0;

    private final com.mathprobe.config.AssessmentProperties properties;

    public SessionPrior(com.mathprobe.config.AssessmentProperties properties) {
        this.properties = properties;
    }

    /**
     * 先验均值。
     *
     * @param session 会话
     * @return θ 均值
     */
    public double mean(AssessmentSession session) {
        Integer startGrade = session.getStartGrade();
        return startGrade == null ? UNKNOWN_MEAN : AbilityScale.meanOfGrade(startGrade);
    }

    /**
     * 先验标准差。
     *
     * @param session 会话
     * @return σ
     */
    public double sigma(AssessmentSession session) {
        return session.getStartGrade() == null ? properties.getPriorSigma() : properties.getGradePriorSigma();
    }
}
