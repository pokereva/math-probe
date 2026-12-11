package com.mathprobe.psychometric;

import com.mathprobe.config.AssessmentProperties;
import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.SessionAnswer;
import com.mathprobe.engine.ItemSelector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自适应测评的蒙特卡洛验证：用模拟学生检验"估得准、测得快、不重复"。
 *
 * <p>这是整套系统的统计地基：如果 θ 估计有偏或选题偏离，前端的实时反馈再漂亮也是假的。
 * 用固定随机种子保证可复现。</p>
 *
 * @author mathprobe
 */
class AdaptiveSimulationTest {

    private static final double[] OFFSETS = {-0.90, -0.25, 0.60};

    private static final String[] LEVELS = {"easy", "medium", "hard"};

    @Test
    void convergesToTrueAbility() {
        AssessmentProperties props = new AssessmentProperties();
        GradeEstimator gradeEstimator = new GradeEstimator();
        AbilityEstimator estimator = new AbilityEstimator(props);
        ItemSelector selector = new ItemSelector(props, gradeEstimator);
        List<Item> pool = syntheticPool();
        Random random = new Random(20261211L);

        double[] truths = {-2.0, -1.0, 0.0, 1.0, 2.0};
        int reps = 16;
        int items = 24;
        int runs = truths.length * reps;
        double[] errors = new double[runs];
        double[] finalSe = new double[runs];
        double[] gradingError = new double[runs];
        double[] targeting = new double[runs];
        int cursor = 0;

        for (double truth : truths) {
            for (int rep = 0; rep < reps; rep++) {
                int startGrade = clampGrade((int) Math.round(AbilityScale.continuousGradeOf(truth)));
                double priorMean = AbilityScale.meanOfGrade(startGrade);
                List<AnswerEvidence> evidences = new ArrayList<>();
                List<SessionAnswer> history = new ArrayList<>();
                AbilityState state = estimator.estimate(List.of(), priorMean, props.getGradePriorSigma());
                double sumDistance = 0.0;
                for (int step = 0; step < items; step++) {
                    ItemSelector.Selection selection = selector.select(pool, history, state, Map.of());
                    assertNotNull(selection, "题库足够，不应选不出题");
                    Item item = selection.item();
                    double p = probability(item, truth);
                    boolean correct = random.nextDouble() < p;
                    evidences.add(new AnswerEvidence(correct, item.getDiscrimination(), item.getDifficulty(),
                            item.getGuessing()));
                    history.add(historyRecord(item, step, correct));
                    state = estimator.estimate(evidences, priorMean, props.getGradePriorSigma());
                    assertTrue(Double.isFinite(state.getTheta()), "θ 必须有限");
                    assertTrue(Double.isFinite(state.getStandardError()), "SE 必须有限");
                    sumDistance += Math.abs(item.getDifficulty() - state.getTheta());
                }
                errors[cursor] = state.getTheta() - truth;
                finalSe[cursor] = state.getStandardError();
                gradingError[cursor] = Math.abs(gradeEstimator.estimate(state).expectedGrade()
                        - AbilityScale.continuousGradeOf(truth));
                targeting[cursor] = sumDistance / items;
                cursor++;
            }
        }

        double meanAbsError = meanAbs(errors);
        double p95 = percentileAbs(errors, 0.95);
        double meanSe = mean(finalSe);
        double gradeWithin = shareWithin(gradingError, 1.25);
        double meanTargeting = mean(targeting);

        System.out.printf("meanAbsError=%.3f p95=%.3f meanSe=%.3f gradeWithin1.25=%.2f targeting=%.3f%n",
                meanAbsError, p95, meanSe, gradeWithin, meanTargeting);

        assertTrue(meanAbsError < 0.45, "24 题后的平均绝对误差应小于 0.45，实际 " + meanAbsError);
        assertTrue(p95 < 0.95, "95 分位误差应小于 0.95，实际 " + p95);
        assertTrue(meanSe < 0.55, "最终标准误应小于 0.55，实际 " + meanSe);
        // 理论值：a=1、c=0.2 时单题 Fisher 信息约 0.16，24 题后 SE≈0.5（即 ±1.25 年级约 75% 命中），
        // 因此这里把门槛设在 70%，既防回归又不过度承诺。
        assertTrue(gradeWithin >= 0.70, "年级定位落在 ±1.25 内的比例应达到 70%，实际 " + gradeWithin);
        assertTrue(meanTargeting < 1.2, "选题难度与当前能力应保持贴近，实际 " + meanTargeting);
    }

    @Test
    void monotonicResponseToAnswers() {
        AssessmentProperties props = new AssessmentProperties();
        AbilityEstimator estimator = new AbilityEstimator(props);
        double priorMean = AbilityScale.meanOfGrade(6);

        List<AnswerEvidence> allCorrect = new ArrayList<>();
        List<AnswerEvidence> allWrong = new ArrayList<>();
        for (int i = 0; i <= 20; i++) {
            double difficulty = AbilityScale.meanOfGrade(6) + OFFSETS[i % OFFSETS.length];
            allCorrect.add(new AnswerEvidence(true, 1.0, difficulty, 0.2));
            allWrong.add(new AnswerEvidence(false, 1.0, difficulty, 0.2));
        }
        AbilityState correctState = estimator.estimate(allCorrect, priorMean, props.getGradePriorSigma());
        AbilityState wrongState = estimator.estimate(allWrong, priorMean, props.getGradePriorSigma());

        assertTrue(correctState.getTheta() > priorMean, "全对应抬高能力估计");
        assertTrue(wrongState.getTheta() < priorMean, "全错应压低能力估计");
        assertTrue(correctState.getStandardError() < 0.7,
                "21 题全对后 SE 应收窄到 0.7 以下，实际 " + correctState.getStandardError());
    }

    @Test
    void selectorNeverRepeatsAndExhaustsGracefully() {
        AssessmentProperties props = new AssessmentProperties();
        ItemSelector selector = new ItemSelector(props, new GradeEstimator());
        AbilityEstimator estimator = new AbilityEstimator(props);
        List<Item> pool = syntheticPool().subList(0, 9);
        List<AnswerEvidence> evidences = new ArrayList<>();
        List<SessionAnswer> history = new ArrayList<>();
        double priorMean = AbilityScale.meanOfGrade(6);
        AbilityState state = estimator.estimate(List.of(), priorMean, props.getGradePriorSigma());
        Set<String> seen = new HashSet<>();
        for (int step = 0; step < pool.size(); step++) {
            ItemSelector.Selection selection = selector.select(pool, history, state, Map.of());
            assertNotNull(selection, "题池未耗尽时应继续选题");
            assertTrue(seen.add(selection.item().getItemKey()), "同一题不得重复出现");
            evidences.add(new AnswerEvidence(true, 1.0, selection.item().getDifficulty(), 0.2));
            history.add(historyRecord(selection.item(), step, true));
            state = estimator.estimate(evidences, priorMean, props.getGradePriorSigma());
        }
        assertNull(selector.select(pool, history, state, Map.of()), "题池耗尽后应返回 null");
        assertEquals(pool.size(), seen.size());
    }

    private static SessionAnswer historyRecord(Item item, int seq, boolean correct) {
        SessionAnswer record = new SessionAnswer();
        record.setItemKey(item.getItemKey());
        record.setItemKp(item.getKpCode());
        record.setSeq(seq + 1);
        record.setCorrect(correct);
        return record;
    }

    private static double probability(Item item, double theta) {
        double exponent = -item.getDiscrimination() * (theta - item.getDifficulty());
        double logistic = 1.0 / (1.0 + Math.exp(exponent));
        return item.getGuessing() + (1.0 - item.getGuessing()) * logistic;
    }

    private static List<Item> syntheticPool() {
        List<Item> pool = new ArrayList<>();
        for (int grade = 1; grade <= AbilityScale.MAX_GRADE; grade++) {
            for (int i = 0; i < OFFSETS.length; i++) {
                Item item = new Item();
                item.setItemKey("syn-" + grade + "-" + LEVELS[i]);
                item.setGrade(grade);
                item.setKpCode("syn-kp-" + grade);
                item.setType("fill");
                item.setLevel(LEVELS[i]);
                item.setStem("合成题 " + grade + "-" + i);
                item.setAnswer("1");
                item.setDiscrimination(1.0);
                item.setDifficulty(AbilityScale.meanOfGrade(grade) + OFFSETS[i]);
                item.setGuessing(0.2);
                pool.add(item);
            }
        }
        return pool;
    }

    private static int clampGrade(int grade) {
        return Math.max(AbilityScale.MIN_GRADE, Math.min(AbilityScale.MAX_GRADE, grade));
    }

    private static double mean(double[] values) {
        double sum = 0.0;
        for (double value : values) {
            sum += value;
        }
        return sum / values.length;
    }

    private static double meanAbs(double[] values) {
        double sum = 0.0;
        for (double value : values) {
            sum += Math.abs(value);
        }
        return sum / values.length;
    }

    private static double percentileAbs(double[] values, double p) {
        double[] sorted = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            sorted[i] = Math.abs(values[i]);
        }
        java.util.Arrays.sort(sorted);
        int index = Math.min(sorted.length - 1, (int) Math.ceil(p * sorted.length) - 1);
        return sorted[index];
    }

    private static double shareWithin(double[] values, double bound) {
        int count = 0;
        for (double value : values) {
            if (value <= bound) {
                count++;
            }
        }
        return (double) count / values.length;
    }
}
