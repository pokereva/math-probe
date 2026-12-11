package com.mathprobe.domain.model;

import com.mathprobe.domain.enums.DifficultyLevel;
import com.mathprobe.domain.enums.ItemType;

import java.util.ArrayList;
import java.util.List;

/**
 * 题目。库表 {@code item} 一行一题，选项与同义答案以 JSON 文本落库，读取时一次解析。
 *
 * @author mathprobe
 */
public class Item {

    private String itemKey;
    private int grade;
    private int semester;
    private String kpCode;
    private String type;
    private String level;
    private String stem;
    private String optionsJson;
    private String answer;
    private String answerAliasesJson;
    private double discrimination;
    private double difficulty;
    private double guessing;
    private String explain;
    private String source;
    private String family;

    /** 解析后的选项，非库表字段。 */
    private List<ItemOption> options = new ArrayList<>();

    /** 解析后的同义答案，非库表字段。 */
    private List<String> answerAliases = new ArrayList<>();

    public ItemType resolveType() {
        return ItemType.fromCode(type);
    }

    public DifficultyLevel resolveLevel() {
        return DifficultyLevel.fromCode(level);
    }

    /**
     * 取某选项的文本。
     *
     * @param key 选项键 A/B/C/D
     * @return 文本，不存在返回 null
     */
    public String optionText(String key) {
        for (ItemOption option : options) {
            if (option.getKey().equalsIgnoreCase(key)) {
                return option.getText();
            }
        }
        return null;
    }

    /**
     * 取某选项的错误认知编码。
     *
     * @param key 选项键
     * @return 错误认知编码，可能为 null
     */
    public String optionMisconception(String key) {
        for (ItemOption option : options) {
            if (option.getKey().equalsIgnoreCase(key)) {
                return option.getMisconception();
            }
        }
        return null;
    }

    public String getItemKey() {
        return itemKey;
    }

    public void setItemKey(String itemKey) {
        this.itemKey = itemKey;
    }

    public int getGrade() {
        return grade;
    }

    public void setGrade(int grade) {
        this.grade = grade;
    }

    public int getSemester() {
        return semester;
    }

    public void setSemester(int semester) {
        this.semester = semester;
    }

    public String getKpCode() {
        return kpCode;
    }

    public void setKpCode(String kpCode) {
        this.kpCode = kpCode;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public String getStem() {
        return stem;
    }

    public void setStem(String stem) {
        this.stem = stem;
    }

    public String getOptionsJson() {
        return optionsJson;
    }

    public void setOptionsJson(String optionsJson) {
        this.optionsJson = optionsJson;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getAnswerAliasesJson() {
        return answerAliasesJson;
    }

    public void setAnswerAliasesJson(String answerAliasesJson) {
        this.answerAliasesJson = answerAliasesJson;
    }

    public double getDiscrimination() {
        return discrimination;
    }

    public void setDiscrimination(double discrimination) {
        this.discrimination = discrimination;
    }

    public double getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(double difficulty) {
        this.difficulty = difficulty;
    }

    public double getGuessing() {
        return guessing;
    }

    public void setGuessing(double guessing) {
        this.guessing = guessing;
    }

    public String getExplain() {
        return explain;
    }

    public void setExplain(String explain) {
        this.explain = explain;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getFamily() {
        return family;
    }

    public void setFamily(String family) {
        this.family = family;
    }

    public List<ItemOption> getOptions() {
        return options;
    }

    public void setOptions(List<ItemOption> options) {
        this.options = options;
    }

    public List<String> getAnswerAliases() {
        return answerAliases;
    }

    public void setAnswerAliases(List<String> answerAliases) {
        this.answerAliases = answerAliases;
    }
}
