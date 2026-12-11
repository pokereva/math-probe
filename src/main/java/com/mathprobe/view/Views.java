package com.mathprobe.view;

import com.mathprobe.domain.model.Misconception;

import java.util.List;
import java.util.Map;

/**
 * 对外视图模型。
 *
 * <p>集中在一个文件里，是为了让"接口契约"一眼可读：所有返回结构都在这，字段名即前端变量名，
 * 统一 lowerCamelCase。均为不可变 record，避免实体直接暴露给前端。</p>
 *
 * @author mathprobe
 */
public final class Views {

    private Views() {
    }

    /**
     * 测评模式。
     *
     * @param code 编码
     * @param label 名称
     * @param description 说明
     * @param items 题量
     * @param seStop 提前结束的标准误阈值
     */
    public record ModeView(String code, String label, String description, int items, double seStop) {
    }

    /**
     * 年级。
     *
     * @param grade 年级
     * @param name 名称
     * @param stage 学段
     */
    public record GradeView(int grade, String name, String stage) {
    }

    /**
     * 领域。
     *
     * @param code 编码
     * @param name 名称
     */
    public record DomainView(String code, String name) {
    }

    /**
     * 知识点（含题量统计）。
     *
     * @param code 编码
     * @param name 名称
     * @param grade 年级
     * @param domainCode 领域编码
     * @param domainName 领域名称
     * @param itemCount 题量
     */
    public record KpView(String code, String name, int grade, String domainCode, String domainName,
                         int itemCount) {
    }

    /**
     * 选项（不含干扰项的错误诊断编码，避免泄露命题意图）。
     *
     * @param key 选项键
     * @param text 选项文本
     */
    public record ItemOptionView(String key, String text) {
    }

    /**
     * 一道题。
     *
     * @param itemKey 题目编码
     * @param grade 年级
     * @param gradeLabel 年级名称
     * @param stage 学段
     * @param kpCode 知识点编码
     * @param kpName 知识点名称
     * @param domain 领域名称
     * @param type 题型
     * @param level 难度档位
     * @param stem 题干
     * @param options 选项（填空为空）
     * @param seq 第几题
     * @param total 总题量
     */
    public record ItemView(String itemKey, int grade, String gradeLabel, String stage, String kpCode,
                           String kpName, String domain, String type, String level, String stem,
                           List<ItemOptionView> options, int seq, int total) {
    }

    /**
     * 能力画像。
     *
     * @param theta 能力值
     * @param standardError 标准误
     * @param gradeEstimate 年级估计（连续值）
     * @param gradeLabel 年级文案
     * @param stage 学段
     * @param ciLow 区间下界年级
     * @param ciHigh 区间上界年级
     * @param confidence 区间可信度
     * @param percentile 百分位
     */
    public record AbilityView(double theta, double standardError, double gradeEstimate, String gradeLabel,
                              String stage, int ciLow, int ciHigh, double confidence, double percentile) {
    }

    /**
     * 进度。
     *
     * @param answered 已答
     * @param total 计划题量
     * @param correct 答对
     * @param accuracy 正确率
     */
    public record ProgressView(int answered, int total, int correct, double accuracy) {
    }

    /**
     * 开始测评的返回。
     *
     * @param sessionId 会话
     * @param mode 模式
     * @param modeLabel 模式名称
     * @param nickname 昵称
     * @param ability 当前能力画像
     * @param item 第一题
     * @param progress 进度
     */
    public record StartView(long sessionId, String mode, String modeLabel, String nickname,
                            AbilityView ability, ItemView item, ProgressView progress) {
    }

    /**
     * 提交作答的返回。
     *
     * @param correct 是否答对
     * @param correctAnswer 正确答案（选项键或填空值）
     * @param correctAnswerText 正确答案文本
     * @param explain 解析
     * @param misconception 错因编码
     * @param misconceptionLabel 错因名称
     * @param ability 更新后的能力画像
     * @param nextItem 下一题，结束时为 null
     * @param progress 进度
     * @param finished 是否已结束
     */
    public record AnswerView(boolean correct, String correctAnswer, String correctAnswerText, String explain,
                             String misconception, String misconceptionLabel, AbilityView ability,
                             ItemView nextItem, ProgressView progress, boolean finished) {
    }

    /**
     * 会话状态。
     *
     * @param sessionId 会话
     * @param status 状态
     * @param ability 能力画像
     * @param item 当前待答题
     * @param progress 进度
     */
    public record StateView(long sessionId, String status, AbilityView ability, ItemView item,
                            ProgressView progress) {
    }

    /**
     * 测评摘要。
     *
     * @param answered 题量
     * @param correct 答对
     * @param accuracy 正确率
     * @param durationMs 用时
     * @param startedAt 开始时间
     * @param finishedAt 结束时间
     */
    public record SummaryView(int answered, int correct, double accuracy, long durationMs, String startedAt,
                              String finishedAt) {
    }

    /**
     * 领域得分。
     *
     * @param code 编码
     * @param name 名称
     * @param answered 作答数
     * @param correct 答对数
     * @param accuracy 正确率
     */
    public record DomainScoreView(String code, String name, int answered, int correct, double accuracy) {
    }

    /**
     * 知识点掌握度。
     *
     * @param code 编码
     * @param name 名称
     * @param grade 年级
     * @param gradeLabel 年级名称
     * @param domainCode 领域
     * @param domainName 领域名称
     * @param answered 作答数
     * @param correct 答对数
     * @param mastery 掌握度 0-1
     * @param masteryLabel 掌握度文案
     */
    public record KpScoreView(String code, String name, int grade, String gradeLabel, String domainCode,
                              String domainName, int answered, int correct, double mastery,
                              String masteryLabel) {
    }

    /**
     * 错因统计。
     *
     * @param code 编码
     * @param label 名称
     * @param description 说明
     * @param count 次数
     * @param samples 样例题干
     */
    public record MisconceptionView(String code, String label, String description, int count,
                                    List<String> samples) {
    }

    /**
     * 能力轨迹点。
     *
     * @param seq 第几题
     * @param theta 答题后能力值
     * @param gradeEstimate 答题后年级估计
     * @param correct 是否答对
     * @param itemGrade 题目年级
     */
    public record TimelinePointView(int seq, double theta, double gradeEstimate, boolean correct,
                                    int itemGrade) {
    }

    /**
     * 逐题回顾。
     *
     * @param seq 第几题
     * @param itemKey 题目编码
     * @param grade 年级
     * @param gradeLabel 年级名称
     * @param kpName 知识点
     * @param type 题型
     * @param stem 题干
     * @param options 选项
     * @param userAnswer 用户作答
     * @param userAnswerText 用户作答文本
     * @param correctAnswer 正确答案
     * @param correctAnswerText 正确答案文本
     * @param correct 是否正确
     * @param explain 解析
     * @param elapsedMs 用时
     * @param misconception 错因
     * @param misconceptionLabel 错因名称
     */
    public record ReviewView(int seq, String itemKey, int grade, String gradeLabel, String kpName, String type,
                             String stem, List<ItemOptionView> options, String userAnswer,
                             String userAnswerText, String correctAnswer, String correctAnswerText,
                             boolean correct, String explain, int elapsedMs, String misconception,
                             String misconceptionLabel) {
    }

    /**
     * 测评结果。
     *
     * @param sessionId 会话
     * @param nickname 昵称
     * @param mode 模式
     * @param modeLabel 模式名称
     * @param status 状态
     * @param finished 是否已结束
     * @param ability 能力画像
     * @param summary 摘要
     * @param domains 领域得分
     * @param knowledgePoints 知识点掌握度
     * @param misconceptions 错因统计
     * @param timeline 能力轨迹
     * @param review 逐题回顾
     * @param aiAvailable 是否可生成智能分析
     */
    public record ResultView(long sessionId, String nickname, String mode, String modeLabel, String status,
                             boolean finished, AbilityView ability, SummaryView summary,
                             List<DomainScoreView> domains, List<KpScoreView> knowledgePoints,
                             List<MisconceptionView> misconceptions, List<TimelinePointView> timeline,
                             List<ReviewView> review, boolean aiAvailable) {
    }

    /**
     * 目录。
     *
     * @param version 版本
     * @param itemCount 题量
     * @param itemCountByGrade 各年级题量
     * @param aiAvailable 是否可生成智能分析
     * @param modes 模式
     * @param grades 年级
     * @param domains 领域
     * @param knowledgePoints 知识点
     * @param misconceptions 错因字典
     */
    public record CatalogView(String version, int itemCount, Map<Integer, Integer> itemCountByGrade,
                              boolean aiAvailable, List<ModeView> modes, List<GradeView> grades,
                              List<DomainView> domains, List<KpView> knowledgePoints,
                              List<Misconception> misconceptions) {
    }

    /**
     * 历史记录条目。
     *
     * @param sessionId 会话
     * @param nickname 昵称
     * @param modeLabel 模式名称
     * @param status 状态
     * @param startedAt 开始时间
     * @param durationMs 用时
     * @param answered 题量
     * @param correct 答对
     * @param accuracy 正确率
     * @param gradeLabel 年级文案
     * @param gradeEstimate 年级估计
     */
    public record HistoryItemView(long sessionId, String nickname, String modeLabel, String status,
                                  String startedAt, long durationMs, int answered, int correct,
                                  double accuracy, String gradeLabel, double gradeEstimate) {
    }

    /**
     * 历史分页。
     *
     * @param total 总数
     * @param page 页码（从 1 开始）
     * @param size 每页
     * @param items 条目
     */
    public record HistoryPageView(int total, int page, int size, List<HistoryItemView> items) {
    }
}
