package com.mathprobe.judge;

import com.mathprobe.domain.enums.ItemType;
import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.ItemOption;
import org.springframework.stereotype.Component;

import java.util.OptionalDouble;

/**
 * 判题器。
 *
 * <p>单选：按选项键判定，且能从错选项反查错误认知；<br>
 * 填空：先比归一化字符串与同义答案，再对双方做数值/表达式求值比较（{@code 3/4} 与 {@code 0.75} 等价）。</p>
 *
 * @author mathprobe
 */
@Component
public class AnswerJudge {

    /** 人工输入小数时的绝对容差，容纳 0.83 ≈ 5/6 这类两位小数舍入。 */
    private static final double ABSOLUTE_TOLERANCE = 5e-3;

    /**
     * 判定作答。
     *
     * @param item 题目
     * @param raw  学生原始作答
     * @return 判定结果
     */
    public Judgement judge(Item item, String raw) {
        if (item == null) {
            return new Judgement(false, null, "");
        }
        if (item.resolveType() == ItemType.SINGLE) {
            return judgeSingle(item, raw);
        }
        return judgeFill(item, raw);
    }

    private Judgement judgeSingle(Item item, String raw) {
        String normalized = AnswerNormalizer.normalizeChoice(raw);
        String chosenKey = normalized;
        for (ItemOption option : item.getOptions()) {
            if (normalized.equals(AnswerNormalizer.normalize(option.getText()))) {
                chosenKey = option.getKey();
                break;
            }
        }
        boolean correct = chosenKey != null && chosenKey.equalsIgnoreCase(item.getAnswer());
        String misconception = null;
        if (!correct) {
            misconception = item.optionMisconception(chosenKey);
            if (misconception == null) {
                misconception = "OTHER";
            }
        }
        return new Judgement(correct, misconception, normalized);
    }

    private Judgement judgeFill(Item item, String raw) {
        String normalized = AnswerNormalizer.normalize(raw);
        if (normalized.isEmpty()) {
            return new Judgement(false, null, "");
        }
        String answer = AnswerNormalizer.normalize(item.getAnswer());
        boolean correct = isEquivalent(normalized, answer);
        if (!correct) {
            for (String alias : item.getAnswerAliases()) {
                if (isEquivalent(normalized, AnswerNormalizer.normalize(alias))) {
                    correct = true;
                    break;
                }
            }
        }
        return new Judgement(correct, correct ? null : null, normalized);
    }

    private boolean isEquivalent(String student, String standard) {
        if (student.equals(standard)) {
            return true;
        }
        OptionalDouble left = ExpressionEvaluator.evaluate(student);
        OptionalDouble right = ExpressionEvaluator.evaluate(standard);
        if (left.isEmpty() || right.isEmpty()) {
            return false;
        }
        double l = left.getAsDouble();
        double r = right.getAsDouble();
        return ExpressionEvaluator.closeEnough(l, r) || Math.abs(l - r) <= ABSOLUTE_TOLERANCE;
    }
}
