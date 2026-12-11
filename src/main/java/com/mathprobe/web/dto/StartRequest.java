package com.mathprobe.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 开始测评请求。
 *
 * <p>所有字段可选：不传即"完全自适应"，从统一先验开始；给了起始年级则收窄先验，减少探路题。</p>
 *
 * @author mathprobe
 */
public record StartRequest(
        @Pattern(regexp = "quick|standard|deep", message = "must be quick / standard / deep")
        String mode,
        @Size(max = 32, message = "nickname too long")
        String nickname,
        @Min(value = 1, message = "grade must be 1-12")
        @Max(value = 12, message = "grade must be 1-12")
        Integer startGrade
) {
}
