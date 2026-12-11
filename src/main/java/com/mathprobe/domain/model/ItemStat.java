package com.mathprobe.domain.model;

import java.time.LocalDateTime;

/**
 * 题目曝光统计。
 *
 * <p>在线校准（算法侧 / 数据侧解耦，手册原语）：<br>
 * ① 曝光次数防"泄题"失衡：高曝光题的参数偏移按曝光量收缩；<br>
 * ② 用全体学生的作答比例反推经验难度，对难度做指数滑动修正（b_offset 限幅 ±0.6）；<br>
 * ③ 作答题量不足时不动，避免单题噪声污染。</p>
 *
 * @author mathprobe
 */
public class ItemStat {

    private String itemKey;
    private int exposure;
    private int correctCount;
    private long totalTimeMs;
    private double bOffset;
    private LocalDateTime updatedAt;

    public String getItemKey() {
        return itemKey;
    }

    public void setItemKey(String itemKey) {
        this.itemKey = itemKey;
    }

    public int getExposure() {
        return exposure;
    }

    public void setExposure(int exposure) {
        this.exposure = exposure;
    }

    public int getCorrectCount() {
        return correctCount;
    }

    public void setCorrectCount(int correctCount) {
        this.correctCount = correctCount;
    }

    public long getTotalTimeMs() {
        return totalTimeMs;
    }

    public void setTotalTimeMs(long totalTimeMs) {
        this.totalTimeMs = totalTimeMs;
    }

    public double getBOffset() {
        return bOffset;
    }

    public void setBOffset(double bOffset) {
        this.bOffset = bOffset;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
