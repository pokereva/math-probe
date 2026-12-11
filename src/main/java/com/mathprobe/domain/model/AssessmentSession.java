package com.mathprobe.domain.model;

import java.time.LocalDateTime;

/**
 * 测评会话。
 *
 * @author mathprobe
 */
public class AssessmentSession {

    private Long id;
    private String clientId;
    private String nickname;
    private String mode;
    private Integer startGrade;
    private String status;
    private double theta;
    private double se;
    private double gradeEstimate;
    private int itemCount;
    private int correctCount;
    private Integer targetItems;
    private String currentItemKey;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private Long durationMs;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public Integer getStartGrade() {
        return startGrade;
    }

    public void setStartGrade(Integer startGrade) {
        this.startGrade = startGrade;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public double getTheta() {
        return theta;
    }

    public void setTheta(double theta) {
        this.theta = theta;
    }

    public double getSe() {
        return se;
    }

    public void setSe(double se) {
        this.se = se;
    }

    public double getGradeEstimate() {
        return gradeEstimate;
    }

    public void setGradeEstimate(double gradeEstimate) {
        this.gradeEstimate = gradeEstimate;
    }

    public int getItemCount() {
        return itemCount;
    }

    public void setItemCount(int itemCount) {
        this.itemCount = itemCount;
    }

    public int getCorrectCount() {
        return correctCount;
    }

    public void setCorrectCount(int correctCount) {
        this.correctCount = correctCount;
    }

    public Integer getTargetItems() {
        return targetItems;
    }

    public void setTargetItems(Integer targetItems) {
        this.targetItems = targetItems;
    }

    public String getCurrentItemKey() {
        return currentItemKey;
    }

    public void setCurrentItemKey(String currentItemKey) {
        this.currentItemKey = currentItemKey;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Long durationMs) {
        this.durationMs = durationMs;
    }
}
