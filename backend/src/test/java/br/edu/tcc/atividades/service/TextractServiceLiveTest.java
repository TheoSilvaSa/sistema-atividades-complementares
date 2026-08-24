package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.textract.TextractClient;

/**
 * Teste de integração real contra o Amazon Textract (DetectDocumentText), usando certificados
 * reais em PDF de src/test/resources/fixtures/. Só roda quando há credenciais AWS resolvíveis no
 * ambiente (variáveis de ambiente, ~/.aws/credentials, role de instância etc.) — nos demais
 * ambientes, o teste é pulado (não falha), para não quebrar CI/máquinas sem acesso à conta de dev.
 *
 * Cobre apenas o passo 1 do pipeline híbrido (extração de texto bruto via AWS), sem depender do
 * Gemini — a extração estruturada ponta a ponta é validada por GeminiExtractionLiveTest.
 */
@Slf4j
class TextractServiceLiveTest {

    private static final String CONTENT_TYPE_PDF = "application/pdf";

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"CertificadoTheoSilvaReact.pdf", "HealthTechDayTheoSilva15h.pdf"})
    void detectarTexto_deveExtrairTextoDeCertificadoPdfRealViaAws(String nomeArquivo) throws IOException {
        assumeTrue(credenciaisAwsDisponiveis(), "Nenhuma credencial AWS resolvível neste ambiente — pulando teste live do Textract.");

        byte[] conteudo = lerFixture(nomeArquivo);

        try (TextractClient textractClient = TextractClient.builder().region(Region.of("us-east-1")).build()) {
            // GeminiExtractionService não é usado por detectarTexto — apenas o passo 1 (AWS) é exercitado aqui.
            TextractService textractService = new TextractService(textractClient, new PdfConversaoService(), null);

            String textoBruto = textractService.detectarTexto(conteudo, CONTENT_TYPE_PDF);

            log.info("[{}] texto bruto extraído ({} caracteres):\n{}", nomeArquivo, textoBruto.length(), textoBruto);

            assertThat(textoBruto)
                .as("Texto bruto extraído de %s não deveria estar vazio", nomeArquivo)
                .isNotBlank();
        }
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
