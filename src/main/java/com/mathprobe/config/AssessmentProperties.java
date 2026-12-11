package com.mathprobe.config;

import com.mathprobe.domain.enums.TestMode;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 测评算法参数。全部可配置，便于调参与压测，而不是散落在代码里的魔法数字。
 *
 * @author mathprobe
 */
@ConfigurationProperties(prefix = "mathprobe.assessment")
public class AssessmentProperties {

    /** 快速模式题量。 */
    private int quickItems = 12;

    /** 标准模式题量。 */
    private int standardItems = 20;

    /** 精准模式题量。 */
    private int deepItems = 28;

    /** 最早允许提前结束的题量。 */
    private int minItems = 10;

    /** 标准误低于该值即可提前结束。 */
    private double seStopThreshold = 0.32;

    /** θ 网格下界。 */
    private double thetaMin = -4.0;

    /** θ 网格上界。 */
    private double thetaMax = 4.0;

    /** θ 网格步长。 */
    private double thetaGridStep = 0.05;

    /** 未指定起始年级时的先验标准差。 */
    private double priorSigma = 1.25;

    /** 指定起始年级后收窄的先验标准差。 */
    private double gradePriorSigma = 0.95;

    /** 选题的年级搜索窗口（±window 个年级）。 */
    private int searchHalfWindow = 2;

    /**
     * 某模式的题量上限。
     *
     * @param mode 模式
     * @return 题量
     */
    public int maxItemsFor(TestMode mode) {
        return switch (mode) {
            case QUICK -> quickItems;
            case DEEP -> deepItems;
            default -> standardItems;
        };
    }

    /**
     * 某模式的停止标准误。
     *
     * @param mode 模式
     * @return 阈值
     */
    public double seStopFor(TestMode mode) {
        return switch (mode) {
            case QUICK -> Math.max(seStopThreshold + 0.06, mode.getDefaultSeStop());
            case DEEP -> Math.min(seStopThreshold - 0.06, mode.getDefaultSeStop());
            default -> seStopThreshold;
        };
    }

    public int getQuickItems() {
        return quickItems;
    }

    public void setQuickItems(int quickItems) {
        this.quickItems = quickItems;
    }

    public int getStandardItems() {
        return standardItems;
    }

    public void setStandardItems(int standardItems) {
        this.standardItems = standardItems;
    }

    public int getDeepItems() {
        return deepItems;
    }

    public void setDeepItems(int deepItems) {
        this.deepItems = deepItems;
    }

    public int getMinItems() {
        return minItems;
    }

    public void setMinItems(int minItems) {
        this.minItems = minItems;
    }

    public double getSeStopThreshold() {
        return seStopThreshold;
    }

    public void setSeStopThreshold(double seStopThreshold) {
        this.seStopThreshold = seStopThreshold;
    }

    public double getThetaMin() {
        return thetaMin;
    }

    public void setThetaMin(double thetaMin) {
        this.thetaMin = thetaMin;
    }

    public double getThetaMax() {
        return thetaMax;
    }

    public void setThetaMax(double thetaMax) {
        this.thetaMax = thetaMax;
    }

    public double getThetaGridStep() {
        return thetaGridStep;
    }

    public void setThetaGridStep(double thetaGridStep) {
        this.thetaGridStep = thetaGridStep;
    }

    public double getPriorSigma() {
        return priorSigma;
    }

    public void setPriorSigma(double priorSigma) {
        this.priorSigma = priorSigma;
    }

    public double getGradePriorSigma() {
        return gradePriorSigma;
    }

    public void setGradePriorSigma(double gradePriorSigma) {
        this.gradePriorSigma = gradePriorSigma;
    }

    public int getSearchHalfWindow() {
        return searchHalfWindow;
    }

    public void setSearchHalfWindow(int searchHalfWindow) {
        this.searchHalfWindow = searchHalfWindow;
    }
}
