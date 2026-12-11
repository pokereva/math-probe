package com.mathprobe.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 错误认知（典型错因）字典项。
 *
 * @author mathprobe
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class Misconception {

    private String code;
    private String label;
    private String description;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
