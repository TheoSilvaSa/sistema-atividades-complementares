package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.config.GeminiProperties;
import br.edu.tcc.atividades.config.TextractProperties;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;

class GeminiExtractionServiceTest {

    private static final String TEXTO_BRUTO = "Certificado de Conclusao\nJoao da Silva\n40 horas\n12/03/2025";
    private static final String URI_ESPERADA =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent?key=chave-de-teste";
    private static final String MODELO_RESERVA = "gemini-3.5-flash-lite";
    private static final String URI_RESERVA =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=chave-de-teste";

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models";
    private static final String JSON_VALIDO = """
        {"nomeAluno":"Joao da Silva","confiancaNome":90,"cargaHoraria":40,"confiancaCargaHoraria":90,\
        "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
        """;
    private static final long READ_TIMEOUT_MS = 300;
    private static final long DEMORA_MS = 1_000;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private MockRestServiceServer mockServer;
    private GeminiExtractionService geminiExtractionService;

    @BeforeEach
    void setUp() {
        geminiExtractionService = criarServico(propriedades("chave-de-teste", 2_000, 3));
    }

    private GeminiExtractionService criarServico(GeminiProperties geminiProperties) {
        RestClient.Builder builder = RestClient.builder().baseUrl(geminiProperties.baseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        return new GeminiExtractionService(
            builder.build(), geminiProperties, new TextractProperties(10_000, 80.0), objectMapper);
    }

    private GeminiProperties propriedades(String apiKey, long totalTimeoutMs, int maxAttempts) {
        return propriedades(apiKey, null, totalTimeoutMs, maxAttempts);
    }

    private GeminiProperties propriedades(String apiKey, String modeloReserva, long totalTimeoutMs, int maxAttempts) {
        return new GeminiProperties(apiKey, "gemini-3.6-flash", modeloReserva, BASE_URL,
            5_000, READ_TIMEOUT_MS, totalTimeoutMs, maxAttempts, 10, 50);
    }

    @Test
    void extrairCampos_deveMapearCamposQuandoRespostaValidaEConfiancaAlta() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"Joao da Silva","confiancaNome":90,"cargaHoraria":40,"confiancaCargaHoraria":90,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90.67}\
                """), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        assertThat(resultado.motivoRevisao()).isNull();
        assertThat(resultado.nomeAlunoDetectado()).isEqualTo("Joao da Silva");
        assertThat(resultado.confiancaNome()).isEqualByComparingTo("90");
        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(40);
        assertThat(resultado.confiancaCargaHoraria()).isEqualByComparingTo("90");
        assertThat(resultado.dataEvento()).isEqualTo(LocalDate.of(2025, 3, 12));
        assertThat(resultado.confiancaDataEvento()).isEqualByComparingTo("92");
        assertThat(resultado.confiancaOcr()).isEqualByComparingTo("90.67");
    }

    @ParameterizedTest
    @CsvSource({"113.5, 113", "2.9, 2", "40, 40"})
    void extrairCampos_deveTruncarFracoesDeHoraParaBaixo(String cargaLida, int cargaEsperada) {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"Joao da Silva","confiancaNome":90,"cargaHoraria":%s,"confiancaCargaHoraria":90,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
                """.formatted(cargaLida)), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(cargaEsperada);
        assertThat(resultado.motivoRevisao()).isNull();
    }

    @Test
    void extrairCampos_deveSinalizarBaixaConfiancaQuandoAbaixoDoMinimo() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"Joao da Silva","confiancaNome":40,"cargaHoraria":40,"confiancaCargaHoraria":45,\
                "dataEvento":"2025-03-12","confiancaDataEvento":50,"confiancaGeral":45}\
                """), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.BAIXA_CONFIANCA_OCR);
    }

    @Test
    void extrairCampos_deveSinalizarCargaHorariaNaoIdentificadaQuandoAusente() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"Joao da Silva","confiancaNome":95,"cargaHoraria":null,"confiancaCargaHoraria":10,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
                """), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA);
        assertThat(resultado.cargaHorariaDeclarada()).isNull();
    }

    @Test
    void extrairCampos_deveSinalizarDivergenciaDeDadosDoAluno() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"Pedro Almeida","confiancaNome":91,"cargaHoraria":40,"confiancaCargaHoraria":90,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
                """), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.DIVERGENCIA_DADOS_ALUNO);
    }

    @Test
    void extrairCampos_naoDeveSinalizarDivergenciaQuandoNomesDiferemApenasPorAcentuacao() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"Theo da Silva Sa","confiancaNome":90,"cargaHoraria":40,"confiancaCargaHoraria":90,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
                """), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Théo da Silva Sá");

        assertThat(resultado.motivoRevisao()).isNull();
    }

    @ParameterizedTest(name = "[{index}] \"{0}\" × \"{1}\" → divergência={2}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
        Theo Silva                       | Gabriel Cândido Ribeiro da Silva        | true
        Theo Silva                       | Théo da Silva Sá                        | false
        Gabriel C. R. Silva              | Gabriel Cândido Ribeiro da Silva        | false
        G. Silva                         | Gabriel Cândido Ribeiro da Silva        | true
        Gabriel                          | Gabriel Cândido Ribeiro da Silva        | true
        Gabriel C. R.                    | Gabriel Cândido Ribeiro da Silva        | true
        SILVA, Gabriel                   | Gabriel Cândido Ribeiro da Silva        | true
        Gabi Silva                       | Gabriel Cândido Ribeiro da Silva        | true
        Gabriela Ribeiro da Silva        | Gabriel Cândido Ribeiro da Silva        | true
        Ana Souza                        | Ana Maria Souza                         | false
        Maria Souza                      | Ana Maria Souza                         | true
        Pedro Alves                      | João Pedro Alves                        | true
        João Alves                       | João Pedro Alves                        | false
        Maria Santos                     | Maria dos Santos Oliveira               | false
        Maria D'Ávila                    | Maria Dávila                            | false
        Ana Silva                        | Ana Ribeiro-Silva                       | false
        Gabriel Silva.                   | Gabriel Cândido Ribeiro da Silva        | false
        Gabriel Souza Filho              | Gabriel Silva Filho                     | true
        Gabriel Filho                    | Gabriel Cândido Ribeiro da Silva Filho  | true
        Gabrel Silva                     | Gabriel Cândido Ribeiro da Silva        | true
        Gabriel Cândido Ribeiro da Silva | Gabriel Silva                           | false
        Gabriel                          | Gabriel                                 | false
        Prof. Gabriel Silva              | Gabriel Cândido Ribeiro da Silva        | false
        Dr. Theo Silva                   | Gabriel Cândido Ribeiro da Silva        | true
        Sra. Ana Souza                   | Ana Maria Souza                         | false
        """)
    void extrairCampos_deveAvaliarDivergenciaDeNome(String nomeExtraido, String nomeCadastro, boolean divergencia) {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":"%s","confiancaNome":95,"cargaHoraria":40,"confiancaCargaHoraria":90,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
                """.formatted(nomeExtraido)), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, nomeCadastro);

        assertThat(resultado.motivoRevisao()).isEqualTo(divergencia ? MotivoRevisao.DIVERGENCIA_DADOS_ALUNO : null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\"", "\"   \""})
    void extrairCampos_naoDeveSinalizarDivergenciaQuandoNomeExtraidoAusente(String nomeExtraidoJson) {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini(
                """
                {"nomeAluno":%s,"confiancaNome":10,"cargaHoraria":40,"confiancaCargaHoraria":90,\
                "dataEvento":"2025-03-12","confiancaDataEvento":92,"confiancaGeral":90}\
                """.formatted(nomeExtraidoJson)), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Gabriel Cândido Ribeiro da Silva");

        assertThat(resultado.motivoRevisao()).isNull();
    }

    @Test
    void extrairCampos_deveRetornarIndisponivelQuandoChaveDeApiAusente() {
        GeminiExtractionService service = criarServico(propriedades("", 2_000, 3));

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
        assertThat(resultado.confiancaOcr()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503, 504})
    void extrairCampos_deveRepetirQuandoGeminiRespondeStatusTransitorio(int status) {
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.valueOf(status)));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(respostaValida());

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isNull();
        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(40);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 404})
    void extrairCampos_naoDeveRepetirQuandoGeminiRespondeErroDoCliente(int status) {
        mockServer.expect(ExpectedCount.once(), requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.valueOf(status)));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    @Test
    void extrairCampos_deveRepetirQuandoRespostaDemoraMaisQueOTimeoutDeLeitura() {
        AtomicInteger requisicoes = new AtomicInteger();
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(comDemora(requisicoes, respostaValida()));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(respostaValida());

        long inicio = System.nanoTime();
        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isNull();
        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(40);
        assertThat(decorridoMs(inicio)).isLessThan(DEMORA_MS);
    }

    @Test
    void extrairCampos_deveDesistirAoAtingirOLimiteDeTentativas() {
        mockServer.expect(ExpectedCount.times(3), requestTo(URI_ESPERADA))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    @Test
    void extrairCampos_deveRespeitarOOrcamentoTotalDeTempo() {
        GeminiExtractionService service = criarServico(propriedades("chave-de-teste", 800, 10));
        AtomicInteger requisicoes = new AtomicInteger();
        mockServer.expect(ExpectedCount.manyTimes(), requestTo(URI_ESPERADA))
            .andRespond(comDemora(requisicoes, respostaValida()));

        long inicio = System.nanoTime();
        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
        assertThat(decorridoMs(inicio)).isLessThan(800 + 300);
        assertThat(requisicoes.get()).isBetween(2, 4);
    }

    @Test
    void extrairCampos_deveDesistirQuandoRetryAfterExcedeOOrcamento() {
        mockServer.expect(ExpectedCount.once(), requestTo(URI_ESPERADA))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).header(HttpHeaders.RETRY_AFTER, "60"));

        long inicio = System.nanoTime();
        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
        assertThat(decorridoMs(inicio)).isLessThan(500);
    }

    @Test
    void extrairCampos_deveUsarModeloReservaQuandoPrincipalResponde503() {
        GeminiExtractionService service = criarServico(propriedades("chave-de-teste", MODELO_RESERVA, 2_000, 3));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(URI_RESERVA)).andRespond(respostaValida());

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isNull();
        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(40);
    }

    @Test
    void extrairCampos_deveUsarModeloReservaQuandoPrincipalEstouraOTimeout() {
        GeminiExtractionService service = criarServico(propriedades("chave-de-teste", MODELO_RESERVA, 2_000, 3));
        AtomicInteger requisicoes = new AtomicInteger();
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(comDemora(requisicoes, respostaValida()));
        mockServer.expect(requestTo(URI_RESERVA)).andRespond(respostaValida());

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isNull();
    }

    @Test
    void extrairCampos_deveAlternarEntreModelosAteOLimiteDeTentativas() {
        GeminiExtractionService service = criarServico(propriedades("chave-de-teste", MODELO_RESERVA, 2_000, 3));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(URI_RESERVA)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    @Test
    void extrairCampos_deveDescartarModeloReservaInexistenteEVoltarAoPrincipal() {
        GeminiExtractionService service = criarServico(propriedades("chave-de-teste", MODELO_RESERVA, 2_000, 3));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(URI_RESERVA)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        mockServer.expect(requestTo(URI_ESPERADA)).andRespond(respostaValida());

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, "Joao da Silva");

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isNull();
    }

    @Test
    void extrairCampos_naoDeveUsarModeloReservaQuandoPrincipalResponde404() {
        GeminiExtractionService service = criarServico(propriedades("chave-de-teste", MODELO_RESERVA, 2_000, 3));
        mockServer.expect(ExpectedCount.once(), requestTo(URI_ESPERADA)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    @Test
    void extrairCampos_naoDeveRepetirQuandoGeminiRetornaErroInterno() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withServerError());

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        mockServer.verify();
        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    @Test
    void extrairCampos_deveRetornarIndisponivelQuandoRespostaNaoEJsonValido() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini("isto nao e um json valido"), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    private ResponseCreator respostaValida() {
        return withSuccess(respostaGemini(JSON_VALIDO), MediaType.APPLICATION_JSON);
    }

    private ResponseCreator comDemora(AtomicInteger requisicoes, ResponseCreator resposta) {
        return request -> {
            requisicoes.incrementAndGet();
            try {
                Thread.sleep(DEMORA_MS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return resposta.createResponse(request);
        };
    }

    private long decorridoMs(long inicio) {
        return (System.nanoTime() - inicio) / 1_000_000;
    }

    private String respostaGemini(String textoInterno) {
        try {
            Map<String, Object> envelope = Map.of(
                "candidates", List.of(Map.of(
                    "content", Map.of(
                        "parts", List.of(Map.of("text", textoInterno))
                    )
                ))
            );
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
