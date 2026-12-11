package com.mathprobe.service;

import com.mathprobe.common.TimeFormats;
import com.mathprobe.config.AiProperties;
import com.mathprobe.domain.enums.SessionStatus;
import com.mathprobe.domain.enums.TestMode;
import com.mathprobe.domain.model.AssessmentSession;
import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.ItemOption;
import com.mathprobe.domain.model.KnowledgePoint;
import com.mathprobe.domain.model.Misconception;
import com.mathprobe.domain.model.SessionAnswer;
import com.mathprobe.judge.AnswerNormalizer;
import com.mathprobe.mapper.SessionAnswerMapper;
import com.mathprobe.psychometric.AbilityEstimator;
import com.mathprobe.psychometric.AbilityScale;
import com.mathprobe.psychometric.AbilityState;
import com.mathprobe.psychometric.AnswerEvidence;
import com.mathprobe.psychometric.GradeEstimator;
import com.mathprobe.psychometric.KnowledgeTracer;
import com.mathprobe.view.AbilityPresenter;
import com.mathprobe.view.Views;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 报告分析：把逐题作答回放成"能力轨迹 + 知识点掌握度 + 错因画像 + 逐题回顾"。
 *
 * <p>设计要点：报告不读会话表里缓存的 θ，而是按作答历史重放一次——这样即便后续调整题目参数、
 * 校准难度偏移，历史报告也能被一致地重算，而不是"当时显示 8 年级、现在显示 9 年级"。</p>
 *
 * @author mathprobe
 */
@Service
public class AnalyticsService {

    /** 未知错因。 */
    private static final String OTHER_MISCONCEPTION = "OTHER";

    /** 每个错因最多保留的样例数。 */
    private static final int MAX_SAMPLES = 3;

    /** 题干样例截断长度。 */
    private static final int SAMPLE_LENGTH = 46;

    private final CatalogService catalogService;

    private final SessionAnswerMapper sessionAnswerMapper;

    private final ItemStatService itemStatService;

    private final AbilityEstimator abilityEstimator;

    private final GradeEstimator gradeEstimator;

    private final SessionPrior sessionPrior;

    private final AbilityPresenter abilityPresenter;

    private final AiProperties aiProperties;

    public AnalyticsService(CatalogService catalogService, SessionAnswerMapper sessionAnswerMapper,
                            ItemStatService itemStatService, AbilityEstimator abilityEstimator,
                            GradeEstimator gradeEstimator, SessionPrior sessionPrior,
                            AbilityPresenter abilityPresenter, AiProperties aiProperties) {
        this.catalogService = catalogService;
        this.sessionAnswerMapper = sessionAnswerMapper;
        this.itemStatService = itemStatService;
        this.abilityEstimator = abilityEstimator;
        this.gradeEstimator = gradeEstimator;
        this.sessionPrior = sessionPrior;
        this.abilityPresenter = abilityPresenter;
        this.aiProperties = aiProperties;
    }

    /**
     * 汇总一份完整报告。
     *
     * @param session 会话
     * @return 报告视图
     */
    public Views.ResultView result(AssessmentSession session) {
        List<SessionAnswer> history = sessionAnswerMapper.findBySession(session.getId());
        AbilityState finalState = replay(session, history);
        List<AnswerEvidence> evidences = evidences(session, history);
        int correct = (int) history.stream().filter(SessionAnswer::isCorrect).count();
        double accuracy = history.isEmpty() ? 0.0 : round1(correct * 100.0 / history.size());
        boolean finished = SessionStatus.FINISHED.getCode().equals(session.getStatus());

        Views.SummaryView summary = new Views.SummaryView(history.size(), correct, accuracy,
                session.getDurationMs(), TimeFormats.display(session.getStartedAt()), TimeFormats.display(session.getFinishedAt()));
        return new Views.ResultView(session.getId(), session.getNickname(), session.getMode(),
                TestMode.fromCode(session.getMode()).getLabel(), session.getStatus(), finished,
                abilityPresenter.view(finalState), summary, domains(history), knowledgePoints(history),
                misconceptions(history), timeline(session, evidences), review(history),
                aiProperties.hasApiKey());
    }

    /**
     * 重放能力估计。
     *
     * @param session 会话
     * @param history 作答历史
     * @return 最终能力
     */
    public AbilityState replay(AssessmentSession session, List<SessionAnswer> history) {
        AbilityState state = AbilityState.prior(abilityEstimator.getGrid(), sessionPrior.mean(session),
                sessionPrior.sigma(session));
        List<AnswerEvidence> evidences = evidences(session, history);
        if (evidences.isEmpty()) {
            return state;
        }
        return abilityEstimator.estimateFrom(state, evidences);
    }

    private List<AnswerEvidence> evidences(AssessmentSession session, List<SessionAnswer> history) {
        Map<String, Double> offsets = itemStatService.offsets();
        List<AnswerEvidence> evidences = new ArrayList<>(history.size());
        for (SessionAnswer record : history) {
            Item item = catalogService.findItem(record.getItemKey()).orElse(null);
            if (item == null) {
                evidences.add(new AnswerEvidence(record.isCorrect(), 1.0,
                        AbilityScale.meanOfGrade(record.getItemGrade()), 0.0));
            } else {
                evidences.add(new AnswerEvidence(record.isCorrect(), item.getDiscrimination(),
                        item.getDifficulty() + offsets.getOrDefault(item.getItemKey(), 0.0),
                        item.getGuessing()));
            }
        }
        return evidences;
    }

    private List<Views.DomainScoreView> domains(List<SessionAnswer> history) {
        Map<String, int[]> counters = new LinkedHashMap<>();
        for (SessionAnswer record : history) {
            KnowledgePoint kp = catalogService.findKnowledgePoint(record.getItemKp());
            if (kp == null) {
                continue;
            }
            int[] counter = counters.computeIfAbsent(kp.getDomain(), key -> new int[3]);
            counter[0]++;
            if (record.isCorrect()) {
                counter[1]++;
            }
        }
        List<Views.DomainScoreView> views = new ArrayList<>();
        for (ViewEntry domain : catalogDomains()) {
            int[] counter = counters.get(domain.code());
            if (counter == null || counter[0] == 0) {
                continue;
            }
            double accuracy = round1(counter[1] * 100.0 / counter[0]);
            views.add(new Views.DomainScoreView(domain.code(), domain.name(), counter[0], counter[1], accuracy));
        }
        return views;
    }

    private List<Views.KpScoreView> knowledgePoints(List<SessionAnswer> history) {
        Map<String, Double> mastery = new HashMap<>();
        Map<String, int[]> counters = new LinkedHashMap<>();
        for (SessionAnswer record : history) {
            String kpCode = record.getItemKp();
            int[] counter = counters.computeIfAbsent(kpCode, key -> new int[2]);
            counter[0]++;
            if (record.isCorrect()) {
                counter[1]++;
            }
            double previous = mastery.getOrDefault(kpCode, KnowledgeTracer.PRIOR);
            mastery.put(kpCode, KnowledgeTracer.update(previous, record.isCorrect()));
        }
        List<Views.KpScoreView> views = new ArrayList<>();
        for (Map.Entry<String, int[]> entry : counters.entrySet()) {
            KnowledgePoint kp = catalogService.findKnowledgePoint(entry.getKey());
            if (kp == null) {
                continue;
            }
            double value = round(mastery.getOrDefault(kp.getCode(), KnowledgeTracer.PRIOR));
            views.add(new Views.KpScoreView(kp.getCode(), kp.getName(), kp.getGrade(),
                    AbilityScale.gradeName(kp.getGrade()), kp.getDomain(),
                    catalogService.domainName(kp.getDomain()), entry.getValue()[0], entry.getValue()[1], value,
                    masteryLabel(value)));
        }
        views.sort(Comparator.comparingInt(Views.KpScoreView::grade)
                .thenComparing(Views.KpScoreView::code));
        return views;
    }

    private List<Views.MisconceptionView> misconceptions(List<SessionAnswer> history) {
        Map<String, List<String>> samples = new LinkedHashMap<>();
        Map<String, Integer> counters = new LinkedHashMap<>();
        for (SessionAnswer record : history) {
            if (record.isCorrect()) {
                continue;
            }
            String code = record.getMisconception() == null ? OTHER_MISCONCEPTION : record.getMisconception();
            counters.merge(code, 1, Integer::sum);
            List<String> bucket = samples.computeIfAbsent(code, key -> new ArrayList<>());
            if (bucket.size() < MAX_SAMPLES) {
                Item item = catalogService.findItem(record.getItemKey()).orElse(null);
                if (item != null) {
                    bucket.add(clip(item.getStem()));
                }
            }
        }
        List<Views.MisconceptionView> views = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counters.entrySet()) {
            Misconception misconception = catalogService.findMisconception(entry.getKey());
            views.add(new Views.MisconceptionView(entry.getKey(),
                    misconception == null ? entry.getKey() : misconception.getLabel(),
                    misconception == null ? "" : misconception.getDescription(),
                    entry.getValue(), samples.getOrDefault(entry.getKey(), List.of())));
        }
        views.sort(Comparator.comparingInt(Views.MisconceptionView::count).reversed());
        return views;
    }

    private List<Views.TimelinePointView> timeline(AssessmentSession session, List<AnswerEvidence> evidences) {
        List<Views.TimelinePointView> points = new ArrayList<>(evidences.size());
        AbilityState state = AbilityState.prior(abilityEstimator.getGrid(), sessionPrior.mean(session),
                sessionPrior.sigma(session));
        List<SessionAnswer> history = sessionAnswerMapper.findBySession(session.getId());
        for (int i = 0; i < evidences.size() && i < history.size(); i++) {
            state = abilityEstimator.estimateFrom(state, List.of(evidences.get(i)));
            SessionAnswer record = history.get(i);
            points.add(new Views.TimelinePointView(record.getSeq(), round(state.getTheta()),
                    round(gradeEstimator.estimate(state).expectedGrade()), record.isCorrect(),
                    record.getItemGrade()));
        }
        return points;
    }

    private List<Views.ReviewView> review(List<SessionAnswer> history) {
        List<Views.ReviewView> views = new ArrayList<>(history.size());
        for (SessionAnswer record : history) {
            Item item = catalogService.findItem(record.getItemKey()).orElse(null);
            List<Views.ItemOptionView> options = new ArrayList<>();
            if (item != null) {
                for (ItemOption option : item.getOptions()) {
                    options.add(new Views.ItemOptionView(option.getKey(), option.getText()));
                }
            }
            String userAnswerText = userAnswerText(item, record.getAnswerRaw());
            String correctAnswer = item == null ? "" : item.getAnswer();
            String correctAnswerText = item == null ? correctAnswer : optionText(item, correctAnswer);
            Misconception misconception = catalogService.findMisconception(record.getMisconception());
            views.add(new Views.ReviewView(record.getSeq(), record.getItemKey(), record.getItemGrade(),
                    AbilityScale.gradeName(record.getItemGrade()),
                    catalogService.knowledgePointName(record.getItemKp()),
                    item == null ? "fill" : item.getType(), item == null ? "" : item.getStem(), options,
                    record.getAnswerRaw(), userAnswerText, correctAnswer, correctAnswerText, record.isCorrect(),
                    item == null ? "" : item.getExplain(), record.getElapsedMs(), record.getMisconception(),
                    misconception == null ? null : misconception.getLabel()));
        }
        return views;
    }

    private String userAnswerText(Item item, String raw) {
        if (raw == null || raw.isBlank()) {
            return "（未作答）";
        }
        if (item == null) {
            return raw;
        }
        String normalized = AnswerNormalizer.normalizeChoice(raw);
        String text = item.optionText(normalized);
        if (text == null) {
            for (ItemOption option : item.getOptions()) {
                if (AnswerNormalizer.normalize(option.getText()).equals(AnswerNormalizer.normalize(raw))) {
                    return option.getText();
                }
            }
        }
        return text == null ? raw : text;
    }

    private String optionText(Item item, String key) {
        String text = item.optionText(key);
        return text == null ? key : text;
    }

    private List<ViewEntry> catalogDomains() {
        List<ViewEntry> entries = new ArrayList<>();
        for (Views.DomainView domain : catalogService.getDomains()) {
            entries.add(new ViewEntry(domain.code(), domain.name()));
        }
        return entries;
    }

    private String masteryLabel(double mastery) {
        if (mastery >= 0.80) {
            return "已掌握";
        }
        if (mastery >= 0.60) {
            return "较熟练";
        }
        if (mastery >= 0.40) {
            return "待巩固";
        }
        return "薄弱";
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        String single = text.replace('\n', ' ').trim();
        return single.length() > SAMPLE_LENGTH ? single.substring(0, SAMPLE_LENGTH) + "…" : single;
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /**
     * 内部使用的领域条目。
     *
     * @param code 领域编码
     * @param name 领域名称
     */
    private record ViewEntry(String code, String name) {
    }
}
