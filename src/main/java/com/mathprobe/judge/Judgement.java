package com.mathprobe.judge;

/**
 * 判定结果。
 *
 * @param correct        是否答对
 * @param misconception  命中的错误认知编码，答对或无法识别时为空
 * @param normalized     归一化后的作答
 * @author mathprobe
 */
public record Judgement(boolean correct, String misconception, String normalized) {
}
