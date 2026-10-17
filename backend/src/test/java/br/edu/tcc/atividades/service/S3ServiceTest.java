package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import br.edu.tcc.atividades.config.ClockConfig;
import br.edu.tcc.atividades.config.S3Properties;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

class S3ServiceTest {

    private S3Client s3Client;
    private S3Presigner s3Presigner;
    private S3Properties s3Properties;
    private S3Service s3Service;

    @BeforeEach
    void setUp() {
        s3Client = mock(S3Client.class);
        s3Presigner = mock(S3Presigner.class);
        s3Properties = new S3Properties("bucket-teste", "a-processar/", "processados/", 300);
        Clock virada = Clock.fixed(Instant.parse("2027-01-01T01:00:00Z"), ClockConfig.FUSO_INSTITUICAO);
        s3Service = new S3Service(s3Client, s3Presigner, s3Properties, virada);
    }

    @Test
    void calcularHashSha256_deveGerarHashConsistenteDe64Caracteres() {
        byte[] conteudo = "conteudo-teste".getBytes(StandardCharsets.UTF_8);

        String hash1 = s3Service.calcularHashSha256(conteudo);
        String hash2 = s3Service.calcularHashSha256(conteudo);

        assertThat(hash1).isEqualTo(hash2).hasSize(64);
    }

    @Test
    void calcularHashSha256_deveGerarHashesDiferentesParaConteudosDiferentes() {
        String hash1 = s3Service.calcularHashSha256("conteudo-a".getBytes(StandardCharsets.UTF_8));
        String hash2 = s3Service.calcularHashSha256("conteudo-b".getBytes(StandardCharsets.UTF_8));

        assertThat(hash1).isNotEqualTo(hash2);
    }

    @Test
    void uploadParaProcessar_deveGerarKeyComPrefixoEExtensaoEChamarPutObject() {
        byte[] conteudo = "dummy".getBytes(StandardCharsets.UTF_8);

        String key = s3Service.uploadParaProcessar(conteudo, "certificado.pdf", "application/pdf");

        assertThat(key).startsWith("a-processar/").endsWith(".pdf");
        verify(s3Client).putObject(any(PutObjectRequest.class), any(RequestBody.class));
    }

    @Test
    void uploadParaProcessar_deveLancarExcecaoParaArquivoSemExtensao() {
        assertThatThrownBy(() -> s3Service.uploadParaProcessar("dummy".getBytes(StandardCharsets.UTF_8), "certificado", "application/pdf"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copiarParaProcessados_deveMontarKeyComAnoDoFusoDaInstituicaoECopiarSemExcluirOrigem() {
        String keyDestino = s3Service.copiarParaProcessados("a-processar/uuid.pdf", 10L, 55L, "hashabc", "pdf");

        assertThat(keyDestino).isEqualTo("processados/2026/10/55_hashabc.pdf");

        ArgumentCaptor<CopyObjectRequest> captor = ArgumentCaptor.forClass(CopyObjectRequest.class);
        verify(s3Client).copyObject(captor.capture());
        assertThat(captor.getValue().sourceKey()).isEqualTo("a-processar/uuid.pdf");
        assertThat(captor.getValue().destinationKey()).isEqualTo(keyDestino);
        verify(s3Client, never()).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void excluir_deveApagarObjetoDoBucket() {
        s3Service.excluir("a-processar/uuid.pdf");

        ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client).deleteObject(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo("bucket-teste");
        assertThat(captor.getValue().key()).isEqualTo("a-processar/uuid.pdf");
    }

    @Test
    void gerarPresignedUrl_deveRetornarUrlProduzidaPeloPresigner() throws Exception {
        PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);
        when(presignedRequest.url()).thenReturn(
            URI.create("https://bucket-teste.s3.amazonaws.com/processados/2026/1/1_hash.pdf?X-Amz-Signature=teste").toURL());
        when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(presignedRequest);

        String url = s3Service.gerarPresignedUrl("processados/2026/1/1_hash.pdf");

        assertThat(url).contains("processados/2026/1/1_hash.pdf");
    }
}
