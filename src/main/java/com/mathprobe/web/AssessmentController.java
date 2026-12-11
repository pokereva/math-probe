package com.mathprobe.web;

import com.mathprobe.common.ApiResponse;
import com.mathprobe.service.AnalyticsService;
import com.mathprobe.service.AssessmentService;
import com.mathprobe.view.Views;
import com.mathprobe.web.dto.AnswerRequest;
import com.mathprobe.web.dto.StartRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 测评接口：开始、作答、刷新状态、提前交卷、历史记录。
 *
 * <p>全部使用 POST/GET + JSON，幂等性由服务层保证：同一道题重复提交只会返回第一次的结果与下一题，
 * 不会重复计分。</p>
 *
 * @author mathprobe
 */
@RestController
@RequestMapping("/api/assessments")
public class AssessmentController {

    private final AssessmentService assessmentService;

    private final AnalyticsService analyticsService;

    private final ClientIdentity clientIdentity;

    public AssessmentController(AssessmentService assessmentService, AnalyticsService analyticsService,
                                ClientIdentity clientIdentity) {
        this.assessmentService = assessmentService;
        this.analyticsService = analyticsService;
        this.clientIdentity = clientIdentity;
    }

    /**
     * 开始一次测评。
     *
     * @param request       开始参数
     * @param httpRequest   请求
     * @param httpResponse  响应
     * @return 会话与第一题
     */
    @PostMapping
    public ApiResponse<Views.StartView> start(@RequestBody StartRequest request,
                                              HttpServletRequest httpRequest,
                                              HttpServletResponse httpResponse) {
        clientIdentity.remember(httpRequest, httpResponse);
        return ApiResponse.ok(assessmentService.start(request, clientIdentity.resolve(httpRequest)));
    }

    /**
     * 提交一道题的作答。
     *
     * @param sessionId 会话
     * @param request   作答
     * @param httpRequest 请求
     * @return 判定结果与下一题
     */
    @PostMapping("/{sessionId}/answers")
    public ApiResponse<Views.AnswerView> answer(@PathVariable Long sessionId,
                                                @RequestBody AnswerRequest request,
                                                HttpServletRequest httpRequest) {
        return ApiResponse.ok(assessmentService.answer(sessionId, request,
                clientIdentity.resolve(httpRequest)));
    }

    /**
     * 查询会话状态（用于刷新页面后恢复）。
     *
     * @param sessionId   会话
     * @param httpRequest 请求
     * @return 状态
     */
    @GetMapping("/{sessionId}")
    public ApiResponse<Views.StateView> state(@PathVariable Long sessionId,
                                              HttpServletRequest httpRequest) {
        return ApiResponse.ok(assessmentService.state(sessionId, clientIdentity.resolve(httpRequest)));
    }

    /**
     * 提前交卷。
     *
     * @param sessionId   会话
     * @param httpRequest 请求
     * @return 状态
     */
    @PostMapping("/{sessionId}/finish")
    public ApiResponse<Views.ResultView> finish(@PathVariable Long sessionId,
                                                HttpServletRequest httpRequest) {
        String clientId = clientIdentity.resolve(httpRequest);
        assessmentService.finish(sessionId, clientId);
        return ApiResponse.ok(analyticsService.result(assessmentService.loadOwned(sessionId, clientId)));
    }

    /**
     * 历史记录。
     *
     * @param page        页码（从 1 开始）
     * @param size        每页条数
     * @param httpRequest 请求
     * @return 历史分页
     */
    @GetMapping
    public ApiResponse<Views.HistoryPageView> history(@RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "10") int size,
                                                      HttpServletRequest httpRequest) {
        return ApiResponse.ok(assessmentService.history(clientIdentity.resolve(httpRequest), page, size));
    }
}
