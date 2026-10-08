package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.config.GeminiConfig;
import br.edu.tcc.atividades.config.GeminiProperties;
import br.edu.tcc.atividades.config.TextractProperties;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.textract.TextractClient;

/**
 * Teste de integração real ponta a ponta do pipeline híbrido: Amazon Textract
 * (DetectDocumentText) + Google Gemini, usando o certificado real de
 * src/test/resources/fixtures/CertificadoTheoSilvaReact.pdf (curso de React concluído por
 * Théo da Silva Sá, 94h, emitido em 19/08/2026).
 *
 * Só roda quando GEMINI_API_KEY está definida no ambiente; também exige credenciais AWS
 * resolvíveis (mesmo mecanismo de TextractServiceLiveTest) — na ausência de qualquer uma delas,
 * o teste é pulado, não falha.
 */
@Slf4j
@EnabledIfEnvironmentVariable(named = "GEMINI_API_KEY", matches = ".+")
class GeminiExtractionLiveTest {

    private static final String CONTENT_TYPE_PDF = "application/pdf";
    private static final String FIXTURE = "CertificadoTheoSilvaReact.pdf";

    @Test
    void analisarDocumento_deveExtrairCamposReaisViaTextractEGemini() throws IOException {
        assumeTrue(credenciaisAwsDisponiveis(), "Nenhuma credencial AWS resolvível neste ambiente — pulando teste live.");

        byte[] conteudo = lerFixture(FIXTURE);

        GeminiProperties geminiProperties = new GeminiProperties(
            System.getenv("GEMINI_API_KEY"),
            System.getenv().getOrDefault("GEMINI_MODEL", "gemini-3.6-flash"),
            System.getenv("GEMINI_FALLBACK_MODEL"),
            System.getenv().getOrDefault("GEMINI_BASE_URL", "https://generativelanguage.googleapis.com/v1beta/models"),
            5_000, 60_000, 90_000, 3, 1_000, 2_000);
        TextractProperties textractProperties = new TextractProperties(10_000, 80.0);
        RestClient restClient = new GeminiConfig(geminiProperties).geminiRestClient();
        GeminiExtractionService geminiExtractionService = new GeminiExtractionService(
            restClient, geminiProperties, textractProperties, new ObjectMapper());

        try (TextractClient textractClient = TextractClient.builder().region(Region.of("us-east-1")).build()) {
            TextractService textractService = new TextractService(textractClient, new PdfConversaoService(), geminiExtractionService);

            TextractExtractionResult resultado = textractService.analisarDocumento(conteudo, CONTENT_TYPE_PDF, "Théo da Silva Sá");

            log.info("nomeAluno=[{}]({}%), cargaHoraria={}h({}%), dataEvento={}({}%), confiancaGeral={}%, motivoRevisao={}",
                resultado.nomeAlunoDetectado(), resultado.confiancaNome(), resultado.cargaHorariaDeclarada(),
                resultado.confiancaCargaHoraria(), resultado.dataEvento(), resultado.confiancaDataEvento(),
                resultado.confiancaOcr(), resultado.motivoRevisao());

            assertThat(resultado.nomeAlunoDetectado()).isNotNull();
            assertThat(removerAcentos(resultado.nomeAlunoDetectado())).contains("THEO DA SILVA SA");
            assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(94);
            assertThat(resultado.dataEvento()).isEqualTo(LocalDate.of(2026, 8, 19));
            assertThat(resultado.confiancaOcr().doubleValue()).isGreaterThanOrEqualTo(80.0);
        }
    }

    private String removerAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toUpperCase(Locale.ROOT);
    }

    private byte[] lerFixture(String nomeArquivo) throws IOException {
        String caminho = "/fixtures/" + nomeArquivo;
        try (InputStream input = getClass().getResourceAsStream(caminho)) {
            if (input == null) {
                throw new IllegalStateException("Fixture não encontrada: " + caminho);
            }
            return input.readAllBytes();
        }
    }

    private boolean credenciaisAwsDisponiveis() {
        try {
            DefaultCredentialsProvider.builder().build().resolveCredentials();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
