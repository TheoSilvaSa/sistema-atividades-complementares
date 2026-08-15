package br.edu.tcc.atividades.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.textract.TextractClient;

@Configuration
@RequiredArgsConstructor
public class AwsConfig {

    private final TextractProperties textractProperties;

    @Value("${app.aws.region}")
    private String region;

    @Bean
    public S3Client s3Client() {
        return S3Client.builder()
            .region(Region.of(region))
            .build();
    }

    @Bean
    public S3Presigner s3Presigner() {
        return S3Presigner.builder()
            .region(Region.of(region))
            .build();
    }

    @Bean
    public TextractClient textractClient() {
        ClientOverrideConfiguration overrideConfiguration = ClientOverrideConfiguration.builder()
            .apiCallTimeout(Duration.ofMillis(textractProperties.timeoutMs()))
            .build();

        return TextractClient.builder()
            .region(Region.of(region))
            .overrideConfiguration(overrideConfiguration)
            .build();
    }
}
