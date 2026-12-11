package com.mathprobe.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 提交作答请求。
 *
 * @author mathprobe
 */
public record AnswerRequest(
        @NotBlank(message = "itemKey is required")
        @Size(max = 64, message = "itemKey too long")
        String itemKey,
        @NotBlank(message = "answer is required")
        @Size(max = 256, message = "answer too long")
        String answer,
        @Min(value = 0, message = "clientSeq must be positive")
        Integer clientSeq,
        @Min(value = 0, message = "elapsedMs must be positive")
        @Max(value = 3_600_000, message = "elapsedMs out of range")
        Integer elapsedMs
) {
}
