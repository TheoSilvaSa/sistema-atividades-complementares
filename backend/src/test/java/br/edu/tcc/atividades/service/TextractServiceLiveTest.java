package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import br.edu.tcc.atividades.config.TextractProperties;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.textract.TextractClient;

/**
 * Teste de integração real contra o Amazon Textract, usando certificados reais em PDF de
 * src/test/resources/fixtures/. Só roda quando há credenciais AWS resolvíveis no ambiente
 * (variáveis de ambiente, ~/.aws/credentials, role de instância etc.) — nos demais ambientes,
 * o teste é pulado (não falha), para não quebrar CI/máquinas sem acesso à conta de dev.
 *
 * A asserção trava em "chamada tecnicamente bem-sucedida" (sem cair em TEXTRACT_INDISPONIVEL),
 * não em "sem nenhum motivo de revisão": a precisão do modelo de QUERIES da Textract sobre um
 * documento real específico está fora do nosso controle e não deve fazer este teste falhar de
 * forma intermitente. O que este teste garante é que PDFs — de 1 ou mais páginas — deixam de
 * cair em indisponibilidade só por causa do formato/paginação do arquivo.
 */
@Slf4j
class TextractServiceLiveTest {

    private static final String CONTENT_TYPE_PDF = "application/pdf";

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"CertificadoTheoSilvaReact.pdf", "HealthTechDayTheoSilva15h.pdf"})
    void analisarDocumento_devePrecessarCertificadoPdfRealSemCairEmIndisponivel(String nomeArquivo) throws IOException {
        assumeTrue(credenciaisAwsDisponiveis(), "Nenhuma credencial AWS resolvível neste ambiente — pulando teste live do Textract.");

        byte[] conteudo = lerFixture(nomeArquivo);
        TextractProperties propriedades = new TextractProperties(10_000, 80.0);

        try (TextractClient textractClient = TextractClient.builder()
                .region(Region.of("us-east-1"))
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                    .apiCallTimeout(Duration.ofMillis(propriedades.timeoutMs()))
                    .build())
                .build()) {

            TextractService textractService = new TextractService(textractClient, propriedades, new PdfConversaoService());

            TextractExtractionResult resultado = textractService.analisarDocumento(conteudo, CONTENT_TYPE_PDF, "Théo da Silva Sá");

            log.info("[{}] nomeAlunoDetectado=[{}]({}%), cargaHorariaDeclarada={}h({}%), dataEvento={}({}%), "
                    + "confiancaOcr={}%, motivoRevisao={}",
                nomeArquivo, resultado.nomeAlunoDetectado(), resultado.confiancaNome(),
                resultado.cargaHorariaDeclarada(), resultado.confiancaCargaHoraria(),
                resultado.dataEvento(), resultado.confiancaDataEvento(),
                resultado.confiancaOcr(), resultado.motivoRevisao());

            assertThat(resultado.motivoRevisao())
                .as("PDF real (%s) não deveria cair em indisponibilidade técnica do Textract", nomeArquivo)
                .isNotEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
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
