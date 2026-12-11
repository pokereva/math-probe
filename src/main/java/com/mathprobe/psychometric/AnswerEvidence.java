package com.mathprobe.psychometric;

/**
 * 一条作答证据：只保留估计需要的最小信息，与数据库实体解耦。
 *
 * @param correct      是否答对
 * @param discrimination 区分度 a
 * @param difficulty   难度 b（已叠加在线校准偏移）
 * @param guessing     猜测参数 c
 * @author mathprobe
 */
public record AnswerEvidence(boolean correct, double discrimination, double difficulty, double guessing) {
}
