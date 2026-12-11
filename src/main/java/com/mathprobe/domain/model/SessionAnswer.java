package com.mathprobe.domain.model;

import java.time.LocalDateTime;

/**
 * 作答记录。{@code thetaBefore / thetaAfter} 保存能力估计的演化轨迹，报告页据此画"能力爬升曲线"。
 *
 * @author mathprobe
 */
public class SessionAnswer {

    private Long id;
    private Long sessionId;
    private int seq;
    private String itemKey;
    private int itemGrade;
    private String itemKp;
    private String answerRaw;
    private boolean correct;
    private String misconception;
    private int elapsedMs;
    private double thetaBefore;
    private double thetaAfter;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public void setSessionId(Long sessionId) {
        this.sessionId = sessionId;
    }

    public int getSeq() {
        return seq;
    }

    public void setSeq(int seq) {
        this.seq = seq;
    }

    public String getItemKey() {
        return itemKey;
    }

    public void setItemKey(String itemKey) {
        this.itemKey = itemKey;
    }

    public int getItemGrade() {
        return itemGrade;
    }

    public void setItemGrade(int itemGrade) {
        this.itemGrade = itemGrade;
    }

    public String getItemKp() {
        return itemKp;
    }

    public void setItemKp(String itemKp) {
        this.itemKp = itemKp;
    }

    public String getAnswerRaw() {
        return answerRaw;
    }

    public void setAnswerRaw(String answerRaw) {
        this.answerRaw = answerRaw;
    }

    public boolean isCorrect() {
        return correct;
    }

    public void setCorrect(boolean correct) {
        this.correct = correct;
    }

    public String getMisconception() {
        return misconception;
    }

    public void setMisconception(String misconception) {
        this.misconception = misconception;
    }

    public int getElapsedMs() {
        return elapsedMs;
    }

    public void setElapsedMs(int elapsedMs) {
        this.elapsedMs = elapsedMs;
    }

    public double getThetaBefore() {
        return thetaBefore;
    }

    public void setThetaBefore(double thetaBefore) {
        this.thetaBefore = thetaBefore;
    }

    public double getThetaAfter() {
        return thetaAfter;
    }

    public void setThetaAfter(double thetaAfter) {
        this.thetaAfter = thetaAfter;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
