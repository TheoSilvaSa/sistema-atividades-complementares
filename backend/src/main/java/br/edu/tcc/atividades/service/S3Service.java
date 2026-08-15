package br.edu.tcc.atividades.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Year;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;

import br.edu.tcc.atividades.config.S3Properties;
import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Service
@RequiredArgsConstructor
public class S3Service {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Properties s3Properties;

    public String calcularHashSha256(byte[] conteudo) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(conteudo);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algoritmo SHA-256 indisponível na JVM", e);
        }
    }

    public String uploadParaProcessar(byte[] conteudo, String nomeArquivoOriginal, String contentType) {
        String extensao = extrairExtensao(nomeArquivoOriginal);
        String key = s3Properties.prefixAProcessar() + UUID.randomUUID() + "." + extensao;
        putObject(key, conteudo, contentType);
        return key;
    }

    public String moverParaProcessados(String keyOrigem, Long alunoId, Long protocoloId, String hashSha256, String extensao) {
        int ano = Year.now().getValue();
        String keyDestino = "%s%d/%d/%d_%s.%s".formatted(
            s3Properties.prefixProcessados(), ano, alunoId, protocoloId, hashSha256, extensao);

        s3Client.copyObject(CopyObjectRequest.builder()
            .sourceBucket(s3Properties.bucketName())
            .sourceKey(keyOrigem)
            .destinationBucket(s3Properties.bucketName())
            .destinationKey(keyDestino)
            .build());

        s3Client.deleteObject(DeleteObjectRequest.builder()
            .bucket(s3Properties.bucketName())
            .key(keyOrigem)
            .build());

        return keyDestino;
    }

    public String uploadResultado(byte[] conteudo, String nomeArquivo, String contentType) {
        String key = s3Properties.prefixResultados() + UUID.randomUUID() + "-" + nomeArquivo;
        putObject(key, conteudo, contentType);
        return key;
    }

    public String gerarPresignedUrl(String key) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
            .bucket(s3Properties.bucketName())
            .key(key)
            .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
            .signatureDuration(Duration.ofSeconds(s3Properties.presignedUrlExpirationSeconds()))
            .getObjectRequest(getObjectRequest)
            .build();

        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }

    private void putObject(String key, byte[] conteudo, String contentType) {
        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
            .bucket(s3Properties.bucketName())
            .key(key)
            .contentType(contentType)
            .build();
        s3Client.putObject(putObjectRequest, RequestBody.fromBytes(conteudo));
    }

    public String extrairExtensao(String nomeArquivo) {
        int idx = nomeArquivo.lastIndexOf('.');
        if (idx == -1 || idx == nomeArquivo.length() - 1) {
            throw new IllegalArgumentException("Arquivo sem extensão válida: " + nomeArquivo);
        }
        return nomeArquivo.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
