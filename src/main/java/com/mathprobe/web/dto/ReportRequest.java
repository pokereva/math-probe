package com.mathprobe.web.dto;

import jakarta.validation.constraints.Size;

/**
 * 智能分析请求。
 *
 * @param focus 关注点，可选（如"如何提升立体几何"），会拼进提示词
 * @author mathprobe
 */
public record ReportRequest(
        @Size(max = 120, message = "focus too long")
        String focus
) {
}
