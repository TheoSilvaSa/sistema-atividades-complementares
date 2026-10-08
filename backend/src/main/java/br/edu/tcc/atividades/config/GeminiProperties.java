package br.edu.tcc.atividades.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.gemini")
public record GeminiProperties(
    String apiKey,
    String model,
    String fallbackModel,
    String baseUrl,
    long connectTimeoutMs,
    long readTimeoutMs,
    long totalTimeoutMs,
    int maxAttempts,
    long backoffInitialMs,
    long minAttemptMs
) {
}
