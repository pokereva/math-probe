package com.mathprobe.service;

import com.mathprobe.common.BizException;
import com.mathprobe.common.ErrorCode;
import com.mathprobe.common.TimeFormats;
import com.mathprobe.config.AssessmentProperties;
import com.mathprobe.domain.enums.SessionStatus;
import com.mathprobe.domain.enums.TestMode;
import com.mathprobe.domain.model.AssessmentSession;
import com.mathprobe.domain.model.Item;
import com.mathprobe.domain.model.ItemOption;
import com.mathprobe.domain.model.KnowledgePoint;
import com.mathprobe.domain.model.Misconception;
import com.mathprobe.domain.model.SessionAnswer;
import com.mathprobe.engine.ItemSelector;
import com.mathprobe.judge.AnswerJudge;
import com.mathprobe.judge.Judgement;
import com.mathprobe.mapper.SessionAnswerMapper;
import com.mathprobe.mapper.SessionMapper;
import com.mathprobe.psychometric.AbilityEstimator;
import com.mathprobe.psychometric.AbilityScale;
import com.mathprobe.psychometric.AbilityState;
import com.mathprobe.psychometric.AnswerEvidence;
import com.mathprobe.psychometric.GradeEstimator;
import com.mathprobe.view.AbilityPresenter;
import com.mathprobe.view.Views;
import com.mathprobe.web.dto.AnswerRequest;
import com.mathprobe.web.dto.StartRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 测评主流程编排：开始 → 作答 → 能力更新 → 选题 → 结束。
 *
 * <p>一次作答要同时完成四件事：判题（含错因识别）、能力后验更新（EAP）、年级定位刷新、下一题选题。
 * 估计与判题都是纯函数，编排层只负责顺序、落库与视图组装，保持"算法 / 数据 / 接口"三层解耦。</p>
 *
 * @author mathprobe
 */
@Service
public class AssessmentService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AssessmentService.class);

    /** 昵称默认值。 */
    private static final String DEFAULT_NICKNAME = "同学";

    /** 昵称最大长度。 */
    private static final int MAX_NICKNAME = 32;

    /** 作答文本最大长度。 */
    private static final int MAX_ANSWER = 256;

    /** 单题耗时上限（一小时）。 */
    private static final int MAX_ELAPSED_MS = 3_600_000;

    /** 未知错因。 */
    private static final String OTHER_MISCONCEPTION = "OTHER";

    private final CatalogService catalogService;

    private final SessionMapper sessionMapper;

    private final SessionAnswerMapper sessionAnswerMapper;

    private final ItemStatService itemStatService;

    private final ItemSelector itemSelector;

    private final AnswerJudge answerJudge;

    private final AbilityEstimator abilityEstimator;

    private final GradeEstimator gradeEstimator;

    private final SessionPrior sessionPrior;

    private final AssessmentProperties properties;

    private final AbilityPresenter abilityPresenter;

    public AssessmentService(CatalogService catalogService, SessionMapper sessionMapper,
                             SessionAnswerMapper sessionAnswerMapper, ItemStatService itemStatService,
                             ItemSelector itemSelector, AnswerJudge answerJudge,
                             AbilityEstimator abilityEstimator, GradeEstimator gradeEstimator,
                             SessionPrior sessionPrior, AssessmentProperties properties,
                             AbilityPresenter abilityPresenter) {
        this.catalogService = catalogService;
        this.sessionMapper = sessionMapper;
        this.sessionAnswerMapper = sessionAnswerMapper;
        this.itemStatService = itemStatService;
        this.itemSelector = itemSelector;
        this.answerJudge = answerJudge;
        this.abilityEstimator = abilityEstimator;
        this.gradeEstimator = gradeEstimator;
        this.sessionPrior = sessionPrior;
        this.properties = properties;
        this.abilityPresenter = abilityPresenter;
    }

    /**
     * 开始一次测评。
     *
     * @param request  开始请求
     * @param clientId 客户端标识
     * @return 首题视图
     */
    public Views.StartView start(StartRequest request, String clientId) {
        TestMode mode = TestMode.fromCode(request == null ? null : request.mode());
        int targetItems = properties.maxItemsFor(mode);

        AssessmentSession session = new AssessmentSession();
        session.setClientId(clientId);
        session.setNickname(normalizeNickname(request == null ? null : request.nickname()));
        session.setMode(mode.getCode());
        session.setStartGrade(request == null ? null : request.startGrade());
        session.setStatus(SessionStatus.IN_PROGRESS.getCode());
        session.setTargetItems(targetItems);
        session.setStartedAt(LocalDateTime.now());

        AbilityState state = abilityEstimator.estimate(List.of(), sessionPrior.mean(session),
                sessionPrior.sigma(session));
        session.setTheta(state.getTheta());
        session.setSe(state.getStandardError());
        session.setGradeEstimate(gradeEstimator.estimate(state).expectedGrade());
        session.setItemCount(0);
        session.setCorrectCount(0);

        sessionMapper.insert(session);
        if (session.getId() == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "会话创建失败（未回填主键）");
        }

        Item next = pickNext(session, state, List.of());
        if (next == null) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "题库为空，无法开始测评");
        }
        session.setCurrentItemKey(next.getItemKey());
        sessionMapper.updateProgress(session);

        return new Views.StartView(session.getId(), mode.getCode(), mode.getLabel(), session.getNickname(),
                abilityPresenter.view(state), itemView(next, 1, targetItems), progressView(0, targetItems, 0));
    }

    /**
     * 提交一题作答。
     *
     * <p>幂等：同一道题重复提交（网络重试）时返回同一份判题结果，而不是再判一次或报错。</p>
     *
     * @param sessionId 会话主键
     * @param request   作答请求
     * @param clientId  客户端标识
     * @return 判题结果 + 下一题
     */
    public Views.AnswerView answer(Long sessionId, AnswerRequest request, String clientId) {
        AssessmentSession session = loadOwned(sessionId, clientId);
        if (request == null || request.itemKey() == null) {
            throw new BizException(ErrorCode.PARAM_REQUIRED, "itemKey 不能为空");
        }

        if (!request.itemKey().equals(session.getCurrentItemKey())) {
            SessionAnswer last = lastAnswer(session.getId());
            if (last != null && last.getItemKey().equals(request.itemKey())
                    && last.getSeq() == session.getItemCount()) {
                return replay(session, last);
            }
            if (SessionStatus.FINISHED.getCode().equals(session.getStatus())) {
                throw new BizException(ErrorCode.SESSION_FINISHED, "本次测评已经结束");
            }
            throw new BizException(ErrorCode.ITEM_STALE, "题目已变更，请刷新后重新作答");
        }

        Item item = catalogService.requireItem(request.itemKey());
        String rawAnswer = truncate(request.answer(), MAX_ANSWER);
        Judgement judgement = answerJudge.judge(item, rawAnswer);

        SessionAnswer answer = new SessionAnswer();
        answer.setSessionId(session.getId());
        answer.setSeq(session.getItemCount() + 1);
        answer.setItemKey(item.getItemKey());
        answer.setItemGrade(item.getGrade());
        answer.setItemKp(item.getKpCode());
        answer.setAnswerRaw(rawAnswer);
        answer.setCorrect(judgement.correct());
        answer.setMisconception(judgement.correct() ? null
                : (judgement.misconception() == null ? OTHER_MISCONCEPTION : judgement.misconception()));
        answer.setElapsedMs(clampElapsed(request.elapsedMs()));
        answer.setThetaBefore(session.getTheta());
        answer.setCreatedAt(LocalDateTime.now());
        sessionAnswerMapper.insert(answer);

        itemStatService.observe(item.getItemKey(), judgement.correct(), answer.getElapsedMs());

        Map<String, Double> offsets = itemStatService.offsets();
        List<SessionAnswer> history = sessionAnswerMapper.findBySession(session.getId());
        AbilityState previous = AbilityState.prior(abilityEstimator.getGrid(),
                sessionPrior.mean(session), sessionPrior.sigma(session));
        AbilityState state = estimateFrom(previous, history, offsets);

        session.setTheta(state.getTheta());
        session.setSe(state.getStandardError());
        session.setGradeEstimate(gradeEstimator.estimate(state).expectedGrade());
        session.setItemCount(history.size());
        session.setCorrectCount((int) history.stream().filter(SessionAnswer::isCorrect).count());
        answer.setThetaAfter(state.getTheta());
        sessionAnswerMapper.updateThetaAfter(answer.getId(), state.getTheta());

        boolean finished = isFinished(session, state);
        Item next = null;
        if (finished) {
            finalizeSession(session);
        } else {
            next = pickNext(session, state, history);
            if (next == null) {
                // 题库被考穿：提前收卷，而不是把学生卡在空题上
                LOGGER.info("item pool exhausted, sessionId={}, answered={}", session.getId(), history.size());
                finished = true;
                finalizeSession(session);
            } else {
                session.setCurrentItemKey(next.getItemKey());
                sessionMapper.updateProgress(session);
            }
        }

        int answered = session.getItemCount();
        int total = targetOf(session);
        Views.ItemView nextView = next == null ? null : itemView(next, answered + 1, total);
        return new Views.AnswerView(judgement.correct(), item.getAnswer(),
                answerText(item, item.getAnswer()), item.getExplain(),
                judgement.correct() ? null : answer.getMisconception(),
                misconceptionLabel(answer.getMisconception()),
                abilityPresenter.view(state), nextView, progressView(answered, total, session.getCorrectCount()),
                finished);
    }

    /**
     * 当前会话状态（刷新页面、断线重连时使用）。
     *
     * @param sessionId 会话主键
     * @param clientId  客户端标识
     * @return 状态视图
     */
    public Views.StateView state(Long sessionId, String clientId) {
        AssessmentSession session = loadOwned(sessionId, clientId);
        List<SessionAnswer> history = sessionAnswerMapper.findBySession(session.getId());
        AbilityState state = estimateFrom(AbilityState.prior(abilityEstimator.getGrid(),
                sessionPrior.mean(session), sessionPrior.sigma(session)), history,
                itemStatService.offsets());

        Item current = null;
        if (SessionStatus.IN_PROGRESS.getCode().equals(session.getStatus())
                && session.getCurrentItemKey() != null) {
            current = catalogService.findItem(session.getCurrentItemKey()).orElse(null);
        }
        int total = targetOf(session);
        Views.ItemView itemView = current == null ? null
                : itemView(current, session.getItemCount() + 1, total);
        return new Views.StateView(session.getId(), session.getStatus(), abilityPresenter.view(state), itemView,
                progressView(session.getItemCount(), total, session.getCorrectCount()));
    }

    /**
     * 提前交卷。
     *
     * @param sessionId 会话主键
     * @param clientId  客户端标识
     * @return 当前状态视图
     */
    public Views.StateView finish(Long sessionId, String clientId) {
        AssessmentSession session = loadOwned(sessionId, clientId);
        if (SessionStatus.IN_PROGRESS.getCode().equals(session.getStatus())) {
            List<SessionAnswer> history = sessionAnswerMapper.findBySession(session.getId());
            AbilityState state = estimateFrom(AbilityState.prior(abilityEstimator.getGrid(),
                    sessionPrior.mean(session), sessionPrior.sigma(session)), history,
                    itemStatService.offsets());
            session.setTheta(state.getTheta());
            session.setSe(state.getStandardError());
            session.setGradeEstimate(gradeEstimator.estimate(state).expectedGrade());
            session.setItemCount(history.size());
            session.setCorrectCount((int) history.stream().filter(SessionAnswer::isCorrect).count());
            finalizeSession(session);
        }
        return state(sessionId, clientId);
    }

    /**
     * 历史记录（按开始时间倒序）。
     *
     * @param clientId 客户端标识
     * @param page     页码，从 1 开始
     * @param size     每页条数
     * @return 分页视图
     */
    public Views.HistoryPageView history(String clientId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(50, Math.max(1, size));
        int total = sessionMapper.countByClient(clientId);
        List<AssessmentSession> sessions = sessionMapper.listByClient(clientId, (safePage - 1) * safeSize, safeSize);
        List<Views.HistoryItemView> items = new ArrayList<>(sessions.size());
        for (AssessmentSession session : sessions) {
            TestMode mode = TestMode.fromCode(session.getMode());
            int answered = session.getItemCount();
            double accuracy = answered == 0 ? 0.0 : round1(session.getCorrectCount() * 100.0 / answered);
            int grade = (int) Math.max(AbilityScale.MIN_GRADE,
                    Math.min(AbilityScale.MAX_GRADE, Math.round(session.getGradeEstimate())));
            items.add(new Views.HistoryItemView(session.getId(), session.getNickname(), mode.getLabel(),
                    session.getStatus(), TimeFormats.display(session.getStartedAt()), session.getDurationMs(), answered,
                    session.getCorrectCount(), accuracy, AbilityScale.labelOf(session.getGradeEstimate()),
                    round(session.getGradeEstimate())));
        }
        return new Views.HistoryPageView(total, safePage, safeSize, items);
    }

    /**
     * 取会话并校验归属；不存在或不属于该客户端时一律按"不存在"处理，避免泄露他人会话。
     *
     * @param sessionId 会话主键
     * @param clientId  客户端标识
     * @return 会话
     */
    public AssessmentSession loadOwned(Long sessionId, String clientId) {
        if (sessionId == null || sessionId <= 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "sessionId 不合法");
        }
        AssessmentSession session = sessionMapper.findById(sessionId);
        if (session == null || !session.getClientId().equals(clientId)) {
            throw new BizException(ErrorCode.SESSION_NOT_FOUND, "会话不存在");
        }
        return session;
    }

    private AbilityState estimateFrom(AbilityState prior, List<SessionAnswer> history,
                                      Map<String, Double> offsets) {
        List<AnswerEvidence> evidences = new ArrayList<>(history.size());
        for (SessionAnswer record : history) {
            Item item = catalogService.findItem(record.getItemKey()).orElse(null);
            double discrimination;
            double difficulty;
            double guessing;
            if (item == null) {
                discrimination = 1.0;
                difficulty = AbilityScale.meanOfGrade(record.getItemGrade());
                guessing = 0.0;
            } else {
                discrimination = item.getDiscrimination();
                difficulty = item.getDifficulty() + offsets.getOrDefault(item.getItemKey(), 0.0);
                guessing = item.getGuessing();
            }
            evidences.add(new AnswerEvidence(record.isCorrect(), discrimination, difficulty, guessing));
        }
        if (evidences.isEmpty()) {
            return prior;
        }
        return abilityEstimator.estimateFrom(prior, evidences);
    }

    private Item pickNext(AssessmentSession session, AbilityState state, List<SessionAnswer> history) {
        ItemSelector.Selection selection = itemSelector.select(catalogService.getItems(), history, state,
                itemStatService.offsets());
        return selection == null ? null : selection.item();
    }

    private boolean isFinished(AssessmentSession session, AbilityState state) {
        if (session.getItemCount() >= targetOf(session)) {
            return true;
        }
        return session.getItemCount() >= properties.getMinItems()
                && state.getStandardError() <= properties.seStopFor(TestMode.fromCode(session.getMode()));
    }

    private void finalizeSession(AssessmentSession session) {
        LocalDateTime now = LocalDateTime.now();
        session.setStatus(SessionStatus.FINISHED.getCode());
        session.setFinishedAt(now);
        session.setCurrentItemKey(null);
        if (session.getStartedAt() != null) {
            session.setDurationMs(Math.max(0, Duration.between(session.getStartedAt(), now).toMillis()));
        }
        sessionMapper.updateProgress(session);
        sessionMapper.finish(session);
    }

    private Views.AnswerView replay(AssessmentSession session, SessionAnswer last) {
        Item item = catalogService.findItem(last.getItemKey()).orElse(null);
        List<SessionAnswer> history = sessionAnswerMapper.findBySession(session.getId());
        AbilityState state = estimateFrom(AbilityState.prior(abilityEstimator.getGrid(),
                sessionPrior.mean(session), sessionPrior.sigma(session)), history,
                itemStatService.offsets());
        int total = targetOf(session);
        Item current = session.getCurrentItemKey() == null ? null
                : catalogService.findItem(session.getCurrentItemKey()).orElse(null);
        boolean finished = SessionStatus.FINISHED.getCode().equals(session.getStatus());
        String correctAnswer = item == null ? "" : item.getAnswer();
        return new Views.AnswerView(last.isCorrect(), correctAnswer,
                item == null ? "" : answerText(item, correctAnswer),
                item == null ? "" : item.getExplain(), last.getMisconception(),
                misconceptionLabel(last.getMisconception()), abilityPresenter.view(state),
                current == null || finished ? null : itemView(current, session.getItemCount() + 1, total),
                progressView(session.getItemCount(), total, session.getCorrectCount()), finished);
    }

    private SessionAnswer lastAnswer(Long sessionId) {
        List<SessionAnswer> history = sessionAnswerMapper.findBySession(sessionId);
        if (history.isEmpty()) {
            return null;
        }
        return history.stream().max(Comparator.comparingInt(SessionAnswer::getSeq)).orElse(null);
    }

    private Views.ItemView itemView(Item item, int seq, int total) {
        KnowledgePoint knowledgePoint = catalogService.findKnowledgePoint(item.getKpCode());
        String domain = knowledgePoint == null ? "" : catalogService.domainName(knowledgePoint.getDomain());
        List<Views.ItemOptionView> options = new ArrayList<>();
        for (ItemOption option : item.getOptions()) {
            options.add(new Views.ItemOptionView(option.getKey(), option.getText()));
        }
        return new Views.ItemView(item.getItemKey(), item.getGrade(),
                AbilityScale.gradeName(item.getGrade()), AbilityScale.stageName(item.getGrade()),
                item.getKpCode(), catalogService.knowledgePointName(item.getKpCode()), domain,
                item.getType(), item.getLevel(), item.getStem(), options, seq, total);
    }

    private Views.ProgressView progressView(int answered, int total, int correct) {
        double accuracy = answered == 0 ? 0.0 : round1(correct * 100.0 / answered);
        return new Views.ProgressView(answered, total, correct, accuracy);
    }

    private String answerText(Item item, String answerKey) {
        if (item == null || answerKey == null) {
            return "";
        }
        String text = item.optionText(answerKey);
        return text == null ? answerKey : text;
    }

    private String misconceptionLabel(String code) {
        if (code == null) {
            return null;
        }
        Misconception misconception = catalogService.findMisconception(code);
        return misconception == null ? code : misconception.getLabel();
    }

    private int targetOf(AssessmentSession session) {
        if (session.getTargetItems() != null && session.getTargetItems() > 0) {
            return session.getTargetItems();
        }
        return properties.maxItemsFor(TestMode.fromCode(session.getMode()));
    }

    private String normalizeNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) {
            return DEFAULT_NICKNAME;
        }
        String trimmed = nickname.trim();
        return trimmed.length() > MAX_NICKNAME ? trimmed.substring(0, MAX_NICKNAME) : trimmed;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static int clampElapsed(Integer elapsedMs) {
        if (elapsedMs == null) {
            return 0;
        }
        return Math.min(MAX_ELAPSED_MS, Math.max(0, elapsedMs));
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
