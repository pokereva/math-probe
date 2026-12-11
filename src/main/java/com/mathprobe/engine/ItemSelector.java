package com.mathprobe.engine;

import com.mathprobe.config.AssessmentProperties;
import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.SessionAnswer;
import com.mathprobe.psychometric.AbilityState;
import com.mathprobe.psychometric.GradeEstimator;
import com.mathprobe.psychometric.Irt;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 自适应选题器。
 *
 * <p>目标函数 = 项目信息量 × 知识点覆盖 × 题型节奏 × 年级贴近度。</p>
 * <p>① 信息量：在能力估计 θ̂ 处 Fisher 信息最大的题，能把 θ 的方差压得最快（CAT 的标准做法）；<br>
 * ② 知识点覆盖：对已考知识点降权、未考过的加权，避免 20 道题全考一元一次方程；<br>
 * ③ 题型节奏：连续三道同题型时降权，防止学生被同一形式"刷"出惯性；<br>
 * ④ 年级贴近度：题目年级越接近当前估计年级，对最终年级判定的信息越多。</p>
 *
 * @author mathprobe
 */
@Component
public class ItemSelector {

    /** 搜索窗口上限：覆盖全部 12 个年级。 */
    private static final int MAX_WINDOW = 12;

    /** 候选不足时每次扩展的窗口。 */
    private static final int WINDOW_STEP = 1;

    /** 窗口内至少要有这么多候选才停止扩展。 */
    private static final int MIN_CANDIDATES = 6;

    /** 连续同题型的观察长度。 */
    private static final int TYPE_MEMORY = 3;

    private final AssessmentProperties props;
    private final GradeEstimator gradeEstimator;

    public ItemSelector(AssessmentProperties props, GradeEstimator gradeEstimator) {
        this.props = props;
        this.gradeEstimator = gradeEstimator;
    }

    /**
     * 选题结果。
     *
     * @param item        题目
     * @param information 选中题在 θ̂ 处的信息量
     * @author mathprobe
     */
    public record Selection(Item item, double information) {
    }

    /**
     * 从题池中挑下一题。
     *
     * @param pool              全部可用题目
     * @param history           已作答记录
     * @param state             当前能力估计
     * @param difficultyOffsets 题目的在线校准偏移
     * @return 选中的题；题库耗尽时返回 null
     */
    public Selection select(Collection<Item> pool, List<SessionAnswer> history, AbilityState state,
                            Map<String, Double> difficultyOffsets) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        Map<String, Item> byKey = new HashMap<>(pool.size() * 2);
        for (Item item : pool) {
            byKey.put(item.getItemKey(), item);
        }
        Set<String> answered = new HashSet<>();
        Map<String, Integer> kpCount = new HashMap<>();
        List<String> recentKps = new ArrayList<>();
        Deque<String> recentTypes = new ArrayDeque<>();
        for (SessionAnswer record : history) {
            answered.add(record.getItemKey());
            kpCount.merge(record.getItemKp(), 1, Integer::sum);
            recentKps.add(record.getItemKp());
            Item answeredItem = byKey.get(record.getItemKey());
            if (answeredItem != null) {
                recentTypes.addLast(answeredItem.getType());
                while (recentTypes.size() > TYPE_MEMORY) {
                    recentTypes.removeFirst();
                }
            }
        }
        double estimatedGrade = gradeEstimator.estimate(state).expectedGrade();
        Map<String, Double> offsets = difficultyOffsets == null ? Map.of() : difficultyOffsets;
        int window = Math.max(1, props.getSearchHalfWindow());
        while (true) {
            Selection best = pickWithin(pool, answered, state, estimatedGrade, window, kpCount, recentKps,
                    recentTypes, offsets);
            if (best != null) {
                return best;
            }
            if (window >= MAX_WINDOW) {
                return null;
            }
            window = Math.min(MAX_WINDOW, window + WINDOW_STEP);
        }
    }

    private Selection pickWithin(Collection<Item> pool, Set<String> answered, AbilityState state,
                                 double estimatedGrade, int window, Map<String, Integer> kpCount,
                                 List<String> recentKps, Deque<String> recentTypes,
                                 Map<String, Double> offsets) {
        Selection best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        int candidates = 0;
        for (Item item : pool) {
            if (answered.contains(item.getItemKey())) {
                continue;
            }
            if (Math.abs(item.getGrade() - estimatedGrade) > window) {
                continue;
            }
            candidates++;
            double b = item.getDifficulty() + offsets.getOrDefault(item.getItemKey(), 0.0);
            double info = Irt.information(state.getTheta(), item.getDiscrimination(), b, item.getGuessing());
            double score = info * coverageFactor(item.getKpCode(), kpCount, recentKps)
                    * typeFactor(item.getType(), recentTypes)
                    * proximityFactor(item.getGrade(), estimatedGrade, window);
            // 加极小的随机扰动：同一套参数的不同学生不必拿到完全相同的题序
            score *= 1.0 + ThreadLocalRandom.current().nextDouble(-0.03, 0.03);
            if (score > bestScore) {
                bestScore = score;
                best = new Selection(item, info);
            }
        }
        if (candidates < MIN_CANDIDATES && window < MAX_WINDOW) {
            return null;
        }
        return best;
    }

    private double coverageFactor(String kpCode, Map<String, Integer> kpCount, List<String> recentKps) {
        int count = kpCount.getOrDefault(kpCode, 0);
        double factor = count == 0 ? 1.30 : 1.0 / (1.0 + 0.55 * count);
        int size = recentKps.size();
        if (size >= 1 && kpCode.equals(recentKps.get(size - 1))) {
            factor *= 0.55;
        } else if (size >= 2 && kpCode.equals(recentKps.get(size - 2))) {
            factor *= 0.75;
        }
        return factor;
    }

    private double typeFactor(String type, Deque<String> recentTypes) {
        if (recentTypes.size() < TYPE_MEMORY) {
            return 1.0;
        }
        for (String recent : recentTypes) {
            if (!type.equals(recent)) {
                return 1.0;
            }
        }
        return 0.70;
    }

    private double proximityFactor(int grade, double estimatedGrade, int window) {
        double gap = Math.min(Math.abs(grade - estimatedGrade), window);
        return 1.15 - 0.15 * (gap / window);
    }
}
