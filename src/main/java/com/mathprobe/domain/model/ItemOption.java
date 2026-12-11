package com.mathprobe.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 选项。
 *
 * <p>{@code misconception} 标记该干扰项对应的典型错误认知，学生选中即可拿到"错因"而非仅"错了"。</p>
 *
 * @author mathprobe
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class ItemOption {

    private String key;
    private String text;
    private String misconception;

    public ItemOption() {
    }

    public ItemOption(String key, String text, String misconception) {
        this.key = key;
        this.text = text;
        this.misconception = misconception;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getMisconception() {
        return misconception;
    }

    public void setMisconception(String misconception) {
        this.misconception = misconception;
    }
}
