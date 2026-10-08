package br.edu.tcc.atividades.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.gemini")
public record GeminiProperties(
    String apiKey,
    String model,
    String baseUrl,
    long connectTimeoutMs,
    long readTimeoutMs
) {
}
