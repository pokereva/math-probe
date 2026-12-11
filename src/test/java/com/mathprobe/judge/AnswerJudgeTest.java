package com.mathprobe.judge;

import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.ItemOption;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 判题器边界测试：全角、空格、小数容差、选项文本识别、干扰项错因。
 *
 * <p>判题是"学生觉得系统公平"的第一道关：0.83 与 5/6 这种等价表达必须判对，
 * 而选项文本与选项键混用也必须能识别。</p>
 *
 * @author mathprobe
 */
class AnswerJudgeTest {

    private final AnswerJudge judge = new AnswerJudge();

    @Test
    void fillAcceptsWhitespaceAndFullWidth() {
        Item item = fillItem("13");
        assertTrue(judge.judge(item, " 13 ").correct());
        assertTrue(judge.judge(item, "１３").correct(), "全角数字应识别");
        assertFalse(judge.judge(item, "31").correct());
    }

    @Test
    void fillAcceptsEquivalentNumericForms() {
        Item item = fillItem("0.5");
        assertTrue(judge.judge(item, "1/2").correct(), "分数与小数等价");
        assertTrue(judge.judge(item, ".5").correct());
        Item fraction = fillItem("2/3");
        assertTrue(judge.judge(fraction, "0.67").correct(), "两位小数应落在容差内");
    }

    @Test
    void singleChoiceUnderstandsKeyAndText() {
        Item item = singleItem("B", "12", "15");
        assertTrue(judge.judge(item, "B").correct());
        assertTrue(judge.judge(item, "b").correct());
        assertTrue(judge.judge(item, "15").correct(), "直接填选项文本也应识别");
        Judgement wrong = judge.judge(item, "12");
        assertFalse(wrong.correct());
        assertEquals("SIGN_ERROR", wrong.misconception(), "干扰项应命中预置错因");
    }

    @Test
    void singleChoiceFallsBackToOtherMisconception() {
        Item item = new Item();
        item.setItemKey("test-fallback");
        item.setType("single");
        item.setAnswer("A");
        item.setStem("题干");
        item.setOptions(List.of(
                new ItemOption("A", "5", null),
                new ItemOption("B", "7", null)));
        Judgement wrong = judge.judge(item, "7");
        assertEquals("OTHER", wrong.misconception(), "未标注错因的干扰项回退为 OTHER");
    }

    @Test
    void blankAnswerIsIncorrect() {
        Judgement judgement = judge.judge(fillItem("7"), "   ");
        assertFalse(judgement.correct());
        assertNull(judgement.misconception());
    }

    @Test
    void aliasesAccepted() {
        Item item = fillItem("0.5");
        item.setAnswerAliases(List.of("二分之一", "1/2"));
        assertTrue(judge.judge(item, "二分之一").correct());
    }

    private static Item fillItem(String answer) {
        Item item = new Item();
        item.setItemKey("test-fill");
        item.setType("fill");
        item.setAnswer(answer);
        item.setStem("题干");
        return item;
    }

    private static Item singleItem(String answerKey, String wrongText, String correctText) {
        Item item = new Item();
        item.setItemKey("test-single");
        item.setType("single");
        item.setAnswer(answerKey);
        item.setStem("题干");
        ItemOption a = new ItemOption("A", correctText, null);
        ItemOption b = new ItemOption("B", correctText, null);
        ItemOption c = new ItemOption("C", wrongText, "SIGN_ERROR");
        if ("B".equals(answerKey)) {
            a = new ItemOption("A", wrongText, "SIGN_ERROR");
            b = new ItemOption("B", correctText, null);
        }
        item.setOptions(List.of(a, b, c));
        return item;
    }
}
