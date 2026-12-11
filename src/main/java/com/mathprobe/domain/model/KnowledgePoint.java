package com.mathprobe.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 知识点。
 *
 * @author mathprobe
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class KnowledgePoint {

    private String code;
    private String name;
    private int grade;
    private String domain;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getGrade() {
        return grade;
    }

    public void setGrade(int grade) {
        this.grade = grade;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }
}
