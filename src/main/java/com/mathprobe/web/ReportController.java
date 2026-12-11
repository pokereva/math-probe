package com.mathprobe.web;

import com.mathprobe.common.ApiResponse;
import com.mathprobe.domain.model.AssessmentSession;
import com.mathprobe.service.AnalyticsService;
import com.mathprobe.service.AssessmentService;
import com.mathprobe.service.ReportService;
import com.mathprobe.view.Views;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 报告接口：结构化报告（一次性 JSON）与 AI 流式诊断（SSE）。
 *
 * <p>SSE 走 GET：前端用 fetch 读取事件流并携带 X-Client-Id 请求头（浏览器原生 EventSource
 * 不允许自定义请求头，会导致身份缺失）。身份与普通接口保持一致，会话归属校验照常生效，
 * 不存在越权读取他人报告的问题。</p>
 *
 * @author mathprobe
 */
@RestController
@RequestMapping("/api/assessments")
public class ReportController {

    private final AssessmentService assessmentService;

    private final AnalyticsService analyticsService;

    private final ReportService reportService;

    private final ClientIdentity clientIdentity;

    public ReportController(AssessmentService assessmentService, AnalyticsService analyticsService,
                            ReportService reportService, ClientIdentity clientIdentity) {
        this.assessmentService = assessmentService;
        this.analyticsService = analyticsService;
        this.reportService = reportService;
        this.clientIdentity = clientIdentity;
    }

    /**
     * 结构化报告：年级定位、领域正确率、知识点掌握度、错因、轨迹、逐题回顾。
     *
     * @param sessionId   会话
     * @param httpRequest 请求
     * @return 报告
     */
    @GetMapping("/{sessionId}/report")
    public ApiResponse<Views.ResultView> report(@PathVariable Long sessionId,
                                                HttpServletRequest httpRequest) {
        AssessmentSession session = assessmentService.loadOwned(sessionId,
                clientIdentity.resolve(httpRequest));
        return ApiResponse.ok(analyticsService.result(session));
    }

    /**
     * AI 流式诊断（未配置密钥时返回 error 事件，前端回退到规则化诊断）。
     *
     * @param sessionId   会话
     * @param focus       学生想重点了解的方面
     * @param httpRequest 请求
     * @return SSE
     */
    @GetMapping(value = "/{sessionId}/report/ai", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter aiReport(@PathVariable Long sessionId,
                               @RequestParam(required = false) String focus,
                               HttpServletRequest httpRequest) {
        AssessmentSession session = assessmentService.loadOwned(sessionId,
                clientIdentity.resolve(httpRequest));
        Views.ResultView result = analyticsService.result(session);
        SseEmitter emitter = new SseEmitter(180_000L);
        emitter.onTimeout(emitter::complete);
        reportService.stream(result, focus, emitter);
        return emitter;
    }
}
