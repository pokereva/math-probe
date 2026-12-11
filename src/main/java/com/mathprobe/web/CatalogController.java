package com.mathprobe.web;

import com.mathprobe.common.ApiResponse;
import com.mathprobe.config.AiProperties;
import com.mathprobe.config.AssessmentProperties;
import com.mathprobe.domain.enums.TestMode;
import com.mathprobe.psychometric.AbilityScale;
import com.mathprobe.service.CatalogService;
import com.mathprobe.view.Views;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 目录接口：前端首屏只需要这一个请求就能知道"题库多大、有哪些模式、12 个年级分别是什么、AI 是否可用"。
 *
 * @author mathprobe
 */
@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CatalogService catalogService;

    private final AssessmentProperties assessmentProperties;

    private final AiProperties aiProperties;

    public CatalogController(CatalogService catalogService, AssessmentProperties assessmentProperties,
                             AiProperties aiProperties) {
        this.catalogService = catalogService;
        this.assessmentProperties = assessmentProperties;
        this.aiProperties = aiProperties;
    }

    /**
     * 题库与测评配置。
     *
     * @return 目录
     */
    @GetMapping("/catalog")
    public ApiResponse<Views.CatalogView> catalog() {
        List<Views.ModeView> modes = Arrays.stream(TestMode.values())
                .map(mode -> new Views.ModeView(mode.getCode(), mode.getLabel(), mode.getDescription(),
                        assessmentProperties.maxItemsFor(mode),
                        round3(assessmentProperties.seStopFor(mode))))
                .toList();
        List<Views.GradeView> grades = IntStream.rangeClosed(1, 12)
                .mapToObj(grade -> new Views.GradeView(grade, AbilityScale.gradeName(grade),
                        AbilityScale.stageName(grade)))
                .toList();
        Views.CatalogView view = new Views.CatalogView(
                catalogService.getVersion(),
                catalogService.getItemCount(),
                catalogService.getItemCountByGrade(),
                aiProperties.hasApiKey(),
                modes, grades,
                catalogService.getDomains(),
                catalogService.getKnowledgePoints(),
                catalogService.getMisconceptions());
        return ApiResponse.ok(view);
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }
}
