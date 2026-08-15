package br.edu.tcc.atividades.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.textract")
public record TextractProperties(
    long timeoutMs,
    double minConfidence
) {
}
