package com.mathprobe.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * DeepSeek 大模型报告配置。
 *
 * <p>未配置 API Key 时 {@code enabled} 仍可为 true，但调用方发现 {@code hasApiKey()} 为 false 会自动
 * 降级为规则报告，并置降级标记 DEGRADED（B0220），而不是报错。</p>
 *
 * @author mathprobe
 */
@ConfigurationProperties(prefix = "mathprobe.ai")
public class AiProperties {

    /** 是否允许调用大模型。 */
    private boolean enabled = true;

    /** OpenAI 兼容接口基地址。 */
    private String baseUrl = "https://api.deepseek.com";

    /** API Key。 */
    private String apiKey = "";

    /** 模型名。 */
    private String model = "deepseek-chat";

    /** 连接超时（毫秒）。 */
    private int connectTimeoutMs = 4000;

    /** 读取超时（毫秒）。 */
    private int readTimeoutMs = 60000;

    /** 输出上限。 */
    private int maxTokens = 1600;

    /** 采样温度。 */
    private double temperature = 0.4;

    /**
     * 是否具备真实调用条件。
     *
     * @return 配置了 Key 且开关打开
     */
    public boolean hasApiKey() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    /**
     * 脱敏后的 Key，便于健康检查展示。
     *
     * @return 形如 sk-***abcd，未配置返回空串
     */
    public String maskedApiKey() {
        if (apiKey == null || apiKey.isBlank()) {
            return "";
        }
        String trimmed = apiKey.trim();
        if (trimmed.length() <= 8) {
            return "***";
        }
        return trimmed.substring(0, 4) + "***" + trimmed.substring(trimmed.length() - 4);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(int maxTokens) {
        this.maxTokens = maxTokens;
    }

    public double getTemperature() {
        return temperature;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }
}
