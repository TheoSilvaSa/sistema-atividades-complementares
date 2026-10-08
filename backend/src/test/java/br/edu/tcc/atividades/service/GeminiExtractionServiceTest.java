package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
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

    private final ObjectMapper objectMapper = new ObjectMapper();

    private MockRestServiceServer mockServer;
    private GeminiExtractionService geminiExtractionService;

    @BeforeEach
    void setUp() {
        GeminiProperties geminiProperties = new GeminiProperties(
            "chave-de-teste", "gemini-3.6-flash", "https://generativelanguage.googleapis.com/v1beta/models", 5_000, 20_000);
        TextractProperties textractProperties = new TextractProperties(10_000, 80.0);

        RestClient.Builder builder = RestClient.builder().baseUrl(geminiProperties.baseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        geminiExtractionService = new GeminiExtractionService(restClient, geminiProperties, textractProperties, objectMapper);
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

    @Test
    void extrairCampos_deveRetornarIndisponivelQuandoChaveDeApiAusente() {
        GeminiProperties semChave = new GeminiProperties("", "gemini-3.6-flash",
            "https://generativelanguage.googleapis.com/v1beta/models", 5_000, 20_000);
        GeminiExtractionService service = new GeminiExtractionService(
            RestClient.builder().build(), semChave, new TextractProperties(10_000, 80.0), objectMapper);

        TextractExtractionResult resultado = service.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
        assertThat(resultado.confiancaOcr()).isNull();
    }

    @Test
    void extrairCampos_deveRetornarIndisponivelQuandoGeminiRetornaErroHttp() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withServerError());

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }

    @Test
    void extrairCampos_deveRetornarIndisponivelQuandoRespostaNaoEJsonValido() {
        mockServer.expect(requestTo(URI_ESPERADA))
            .andRespond(withSuccess(respostaGemini("isto nao e um json valido"), MediaType.APPLICATION_JSON));

        TextractExtractionResult resultado = geminiExtractionService.extrairCampos(TEXTO_BRUTO, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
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
