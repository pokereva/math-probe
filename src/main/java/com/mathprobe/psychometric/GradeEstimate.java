package com.mathprobe.psychometric;

/**
 * 年级定位结果。
 *
 * @param expectedGrade 期望年级（连续值，如 7.42）
 * @param lowGrade      置信区间下界（年级，含）
 * @param highGrade     置信区间上界（年级，含）
 * @param confidence    区间覆盖的后验概率
 * @param label         带学期的定位文案，如"初一·下学期"
 * @param percentile    同龄人中大致百分位（0-100）
 * @author mathprobe
 */
public record GradeEstimate(double expectedGrade, int lowGrade, int highGrade, double confidence,
                            String label, double percentile) {
}
