package br.edu.tcc.atividades.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.s3")
public record S3Properties(
    String bucketName,
    String prefixAProcessar,
    String prefixProcessados,
    String prefixResultados,
    long presignedUrlExpirationSeconds
) {
}
