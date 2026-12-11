package com.mathprobe.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.mathprobe.config.AiProperties;
import com.mathprobe.view.Views;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

/**
 * AI 学习报告：把结构化测评结果交给大模型，流式生成针对性诊断。
 *
 * <p>三条原则：<br>
 * ① 模型只做"解释"，不做"判定"——年级、正确率、掌握度全部来自后端计算，提示词里只允许引用；<br>
 * ② 密钥只在服务端使用，前端永远拿不到；未配置密钥时优雅降级，前端改用规则化报告；<br>
 * ③ 流式转发：DeepSeek 的 token 逐个推给浏览器，学生不用等十几秒才看到第一个字。</p>
 *
 * @author mathprobe
 */
@Service
public class ReportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReportService.class);

    /** 专注于某方面的追问最大长度。 */
    private static final int MAX_FOCUS = 120;

    /** 提示词里最多列出的薄弱知识点数。 */
    private static final int MAX_WEAK_KPS = 6;

    /** 提示词里最多列出的错因数。 */
    private static final int MAX_WEAK_MISCONCEPTIONS = 3;

    /** 提示词里最多引用的错题数。 */
    private static final int MAX_WRONG_SAMPLES = 3;

    /** 系统提示词。 */
    private static final String SYSTEM_PROMPT = """
            你是一位有 15 年经验的初中/高中数学教研老师，正在为一名学生撰写个性化测评诊断。
            写作要求：
            1. 使用 Markdown，按以下小标题分段，每段 2–4 句：## 能力定位、## 你的优势、## 需要突破的薄弱环节、## 错因诊断、## 学习建议、## 下一步训练；
            2. 只引用材料中给出的数字与事实，不要编造题目、分数或不存在的知识点；
            3. 语气客观、具体、鼓励，避免空话套话；面向学生本人（用"你"）；
            4. 总长度 350–600 字，不要输出与诊断无关的寒暄。
            """;

    private final AiProperties aiProperties;

    private final ObjectMapper json;

    private final Executor executor;

    private final HttpClient httpClient;

    public ReportService(AiProperties aiProperties, ObjectMapper json,
                         @Qualifier("reportExecutor") Executor executor) {
        this.aiProperties = aiProperties;
        this.json = json;
        this.executor = executor;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(500, aiProperties.getConnectTimeoutMs())))
                .build();
    }

    /**
     * 启动流式报告生成。
     *
     * @param result  报告数据
     * @param focus   学生关注的方面，可为空
     * @param emitter SSE 通道
     */
    public void stream(Views.ResultView result, String focus, SseEmitter emitter) {
        if (!aiProperties.hasApiKey()) {
            sendError(emitter, "AI_DISABLED", "未配置 AI 密钥，已为你生成规则化诊断");
            return;
        }
        try {
            executor.execute(() -> generate(result, focus, emitter));
        } catch (RuntimeException ex) {
            LOGGER.warn("report task rejected: {}", ex.getMessage());
            sendError(emitter, "BUSY", "报告生成线程池繁忙，请稍后重试");
        }
    }

    private void generate(Views.ResultView result, String focus, SseEmitter emitter) {
        long began = System.currentTimeMillis();
        try {
            String payload = buildPayload(result, focus);
            HttpRequest request = HttpRequest.newBuilder(URI.create(trimSlash(aiProperties.getBaseUrl()) + "/chat/completions"))
                    .timeout(Duration.ofMillis(aiProperties.getReadTimeoutMs()))
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .header("Authorization", "Bearer " + aiProperties.getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<Stream<String>> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofLines());
            if (response.statusCode() != 200) {
                String detail = preview(response.body());
                LOGGER.warn("ai report failed, status={}, body={}", response.statusCode(), detail);
                sendError(emitter, "UPSTREAM", "AI 服务暂时不可用（" + response.statusCode() + "）");
                return;
            }

            StringBuilder collected = new StringBuilder();
            Stream<String> lines = response.body();
            Iterator<String> iterator = lines.iterator();
            while (iterator.hasNext()) {
                String line = iterator.next();
                if (line.isEmpty() || line.startsWith(":")) {
                    continue;
                }
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if ("[DONE]".equals(data)) {
                    break;
                }
                String delta = deltaOf(data);
                if (delta == null || delta.isEmpty()) {
                    continue;
                }
                collected.append(delta);
                emitter.send(SseEmitter.event().name("delta").data(delta));
            }
            emitter.send(SseEmitter.event().name("done").data(collected.length()));
            emitter.complete();
            LOGGER.info("ai report done, chars={}, cost={}ms", collected.length(),
                    System.currentTimeMillis() - began);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            sendError(emitter, "INTERRUPTED", "报告生成被中断");
        } catch (IOException ex) {
            LOGGER.warn("ai report io failed: {}", ex.getMessage());
            sendError(emitter, "NETWORK", "网络中断，报告未生成完整");
        } catch (UncheckedIOException ex) {
            LOGGER.warn("ai report stream failed: {}", ex.getMessage());
            sendError(emitter, "NETWORK", "网络中断，报告未生成完整");
        } catch (RuntimeException ex) {
            LOGGER.error("ai report unexpected error", ex);
            sendError(emitter, "SYSTEM", "报告生成失败，请稍后重试");
        }
    }

    private String deltaOf(String data) {
        try {
            var node = json.readTree(data);
            var choices = node.get("choices");
            if (choices == null || !choices.isArray() || choices.isEmpty()) {
                return null;
            }
            var delta = choices.get(0).get("delta");
            if (delta == null) {
                return null;
            }
            var content = delta.get("content");
            return content == null ? null : content.asText();
        } catch (JsonProcessingException ex) {
            LOGGER.debug("skip unparsable ai chunk: {}", ex.getMessage());
            return null;
        }
    }

    private String buildPayload(Views.ResultView result, String focus) throws JsonProcessingException {
        ObjectNode root = json.createObjectNode();
        root.put("model", aiProperties.getModel());
        root.put("stream", true);
        root.put("temperature", aiProperties.getTemperature());
        root.put("max_tokens", aiProperties.getMaxTokens());
        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", SYSTEM_PROMPT);
        messages.addObject().put("role", "user").put("content", buildUserPrompt(result, focus));
        return json.writeValueAsString(root);
    }

    private String buildUserPrompt(Views.ResultView result, String focus) {
        StringBuilder prompt = new StringBuilder(1024);
        prompt.append("【学生测评数据】\n");
        prompt.append("姓名：").append(result.nickname()).append('\n');
        prompt.append("测评模式：").append(result.modeLabel()).append('\n');
        Views.AbilityView ability = result.ability();
        prompt.append("能力定位：").append(ability.gradeLabel()).append("，同龄人百分位约 ")
                .append(ability.percentile()).append("%\n");
        Views.SummaryView summary = result.summary();
        prompt.append("完成题量：").append(summary.answered()).append(" 题，答对 ")
                .append(summary.correct()).append(" 题，正确率 ").append(summary.accuracy()).append("%\n");
        if (summary.durationMs() > 0) {
            prompt.append("用时：").append(summary.durationMs() / 60000).append(" 分钟\n");
        }
        if (!result.domains().isEmpty()) {
            prompt.append("各领域正确率：\n");
            for (Views.DomainScoreView domain : result.domains()) {
                prompt.append("- ").append(domain.name()).append("：").append(domain.accuracy())
                        .append("%（").append(domain.correct()).append('/').append(domain.answered()).append("）\n");
            }
        }
        List<Views.KpScoreView> weak = result.knowledgePoints().stream()
                .filter(kp -> kp.mastery() < 0.6)
                .limit(MAX_WEAK_KPS)
                .toList();
        if (!weak.isEmpty()) {
            prompt.append("掌握度偏低的知识点：\n");
            for (Views.KpScoreView kp : weak) {
                prompt.append("- ").append(kp.name()).append("（").append(kp.gradeLabel()).append("，掌握度 ")
                        .append(kp.mastery()).append("，").append(kp.masteryLabel()).append("）\n");
            }
        }
        if (!result.misconceptions().isEmpty()) {
            prompt.append("典型错因：\n");
            result.misconceptions().stream().limit(MAX_WEAK_MISCONCEPTIONS).forEach(mis -> {
                prompt.append("- ").append(mis.label()).append("：出现 ").append(mis.count()).append(" 次\n");
            });
        }
        List<Views.ReviewView> wrong = result.review().stream().filter(r -> !r.correct())
                .limit(MAX_WRONG_SAMPLES).toList();
        if (!wrong.isEmpty()) {
            prompt.append("部分错题：\n");
            for (Views.ReviewView review : wrong) {
                prompt.append("- 【").append(review.kpName()).append("】").append(review.stem())
                        .append("；学生答案：").append(review.userAnswerText())
                        .append("；正确答案：").append(review.correctAnswerText()).append('\n');
            }
        }
        if (focus != null && !focus.isBlank()) {
            String trimmed = focus.trim();
            if (trimmed.length() > MAX_FOCUS) {
                trimmed = trimmed.substring(0, MAX_FOCUS);
            }
            prompt.append("学生特别想知道：").append(trimmed).append('\n');
        }
        prompt.append("\n请按系统要求输出诊断报告。");
        return prompt.toString();
    }

    private void sendError(SseEmitter emitter, String code, String message) {
        try {
            emitter.send(SseEmitter.event().name("error").data("{\"code\":\"" + code + "\",\"message\":\""
                    + message + "\"}"));
            emitter.complete();
        } catch (IOException ex) {
            LOGGER.debug("sse error channel closed: {}", ex.getMessage());
        }
    }

    private static String trimSlash(String url) {
        String value = url == null ? "" : url.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static String preview(Stream<String> lines) {
        StringBuilder sb = new StringBuilder(300);
        try (Stream<String> stream = lines) {
            stream.limit(20).forEach(line -> {
                if (sb.length() < 280) {
                    sb.append(line).append(' ');
                }
            });
        }
        return sb.toString();
    }
}
