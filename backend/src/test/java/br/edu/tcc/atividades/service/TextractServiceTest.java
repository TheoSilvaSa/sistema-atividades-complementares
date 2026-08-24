package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.config.TextractProperties;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.AnalyzeDocumentRequest;
import software.amazon.awssdk.services.textract.model.AnalyzeDocumentResponse;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.Query;
import software.amazon.awssdk.services.textract.model.Relationship;
import software.amazon.awssdk.services.textract.model.RelationshipType;

class TextractServiceTest {

    private static final String ALIAS_NOME_ALUNO = "NOME_ALUNO";
    private static final String ALIAS_CARGA_HORARIA = "CARGA_HORARIA";
    private static final String ALIAS_DATA_EVENTO = "DATA_EVENTO";

    private TextractClient textractClient;
    private TextractService textractService;

    private static final String CONTENT_TYPE = "image/png";

    @BeforeEach
    void setUp() {
        textractClient = mock(TextractClient.class);
        TextractProperties properties = new TextractProperties(5000, 80.0);
        textractService = new TextractService(textractClient, properties, new PdfConversaoService());
    }

    @Test
    void analisarDocumento_deveExtrairMetadadosQuandoConfiancaAltaESemDivergencia() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 88f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, "Joao da Silva");

        assertThat(resultado.motivoRevisao()).isNull();
        assertThat(resultado.nomeAlunoDetectado()).isEqualTo("Joao da Silva");
        assertThat(resultado.confiancaNome()).isEqualByComparingTo("88.00");
        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(40);
        assertThat(resultado.confiancaCargaHoraria()).isEqualByComparingTo("90.00");
        assertThat(resultado.confiancaDataEvento()).isEqualByComparingTo("92.00");
        assertThat(resultado.confiancaOcr().doubleValue()).isGreaterThanOrEqualTo(80.0);
    }

    @Test
    void analisarDocumento_deveSinalizarBaixaConfiancaQuandoAbaixoDoMinimo() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 50f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 45f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 40f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.BAIXA_CONFIANCA_OCR);
    }

    @Test
    void analisarDocumento_naoDeveZerarConfiancaQuandoApenasParteDosCamposEIdentificada() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.confiancaOcr().doubleValue()).isEqualTo(91.0);
    }

    @Test
    void analisarDocumento_deveSinalizarCargaHorariaNaoIdentificadaQuandoAusente() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 95f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA);
        assertThat(resultado.cargaHorariaDeclarada()).isNull();
    }

    @Test
    void analisarDocumento_deveSinalizarDivergenciaDeDadosDoAluno() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Pedro Almeida", 91f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, "Joao da Silva");

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.DIVERGENCIA_DADOS_ALUNO);
    }

    @Test
    void analisarDocumento_deveParsearDataPorExtensoEmPortugues() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 90f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "19 de Agosto de 2026", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.dataEvento()).isEqualTo(LocalDate.of(2026, 8, 19));
    }

    @Test
    void analisarDocumento_deveParsearDataPorExtensoComMesMinusculo() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 90f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "10 de maio de 2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.dataEvento()).isEqualTo(LocalDate.of(2025, 5, 10));
    }

    @Test
    void analisarDocumento_deveParsearDataNoFormatoIso() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 90f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "2026-08-19", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.dataEvento()).isEqualTo(LocalDate.of(2026, 8, 19));
    }

    @Test
    void analisarDocumento_deveExtrairCargaHorariaDeTextoComRuido() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Joao da Silva", 90f),
            par(ALIAS_CARGA_HORARIA, "94 horas no total", 90f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.cargaHorariaDeclarada()).isEqualTo(94);
    }

    @Test
    void analisarDocumento_naoDeveSinalizarDivergenciaQuandoNomesDiferemApenasPorAcentuacao() {
        AnalyzeDocumentResponse response = respostaCom(
            par(ALIAS_NOME_ALUNO, "Theo da Silva Sa", 90f),
            par(ALIAS_CARGA_HORARIA, "40 horas", 90f),
            par(ALIAS_DATA_EVENTO, "12/03/2025", 92f)
        );
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class))).thenReturn(response);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, "Théo da Silva Sá");

        assertThat(resultado.motivoRevisao()).isNull();
    }

    @Test
    void analisarDocumento_deveRetornarIndisponivelQuandoTextractLancaExcecao() {
        when(textractClient.analyzeDocument(any(AnalyzeDocumentRequest.class)))
            .thenThrow(SdkClientException.create("Timeout simulado"));

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
        assertThat(resultado.cargaHorariaDeclarada()).isNull();
    }

    private record ParQuery(String alias, String texto, Float confianca) {
    }

    private ParQuery par(String alias, String texto, Float confianca) {
        return new ParQuery(alias, texto, confianca);
    }

    private AnalyzeDocumentResponse respostaCom(ParQuery... pares) {
        List<Block> blocks = new java.util.ArrayList<>();
        int contador = 0;
        for (ParQuery par : pares) {
            String queryId = "q" + contador;
            String resultId = "r" + contador;
            contador++;

            blocks.add(Block.builder()
                .blockType(BlockType.QUERY)
                .id(queryId)
                .query(Query.builder().alias(par.alias()).build())
                .relationships(Relationship.builder()
                    .type(RelationshipType.ANSWER)
                    .ids(List.of(resultId))
                    .build())
                .build());

            blocks.add(Block.builder()
                .blockType(BlockType.QUERY_RESULT)
                .id(resultId)
                .text(par.texto())
                .confidence(par.confianca())
                .build());
        }
        return AnalyzeDocumentResponse.builder().blocks(blocks).build();
    }
}
