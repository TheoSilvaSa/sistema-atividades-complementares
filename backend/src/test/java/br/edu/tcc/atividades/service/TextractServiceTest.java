package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextRequest;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextResponse;

class TextractServiceTest {

    private static final String CONTENT_TYPE = "image/png";

    private TextractClient textractClient;
    private GeminiExtractionService geminiExtractionService;
    private TextractService textractService;

    @BeforeEach
    void setUp() {
        textractClient = mock(TextractClient.class);
        geminiExtractionService = mock(GeminiExtractionService.class);
        textractService = new TextractService(textractClient, new PdfConversaoService(), geminiExtractionService);
    }

    @Test
    void analisarDocumento_deveConcatenarLinhasEDelegarParaOGemini() {
        DetectDocumentTextResponse response = respostaComLinhas("Certificado de Conclusão", "Carga horaria: 40 horas");
        when(textractClient.detectDocumentText(any(DetectDocumentTextRequest.class))).thenReturn(response);

        TextractExtractionResult resultadoEsperado = new TextractExtractionResult(
            "Joao da Silva", new BigDecimal("90.00"), 40, new BigDecimal("90.00"),
            LocalDate.of(2025, 3, 12), new BigDecimal("92.00"), new BigDecimal("90.67"), null);
        when(geminiExtractionService.extrairCampos(anyString(), eq("Joao da Silva"))).thenReturn(resultadoEsperado);

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, "Joao da Silva");

        assertThat(resultado).isEqualTo(resultadoEsperado);
        verify(geminiExtractionService).extrairCampos("Certificado de Conclusão\nCarga horaria: 40 horas", "Joao da Silva");
    }

    @Test
    void analisarDocumento_deveRetornarIndisponivelQuandoTextractLancaExcecao() {
        when(textractClient.detectDocumentText(any(DetectDocumentTextRequest.class)))
            .thenThrow(SdkClientException.create("Timeout simulado"));

        TextractExtractionResult resultado = textractService.analisarDocumento("bytes".getBytes(), CONTENT_TYPE, null);

        assertThat(resultado.motivoRevisao()).isEqualTo(MotivoRevisao.TEXTRACT_INDISPONIVEL);
        assertThat(resultado.cargaHorariaDeclarada()).isNull();
    }

    private DetectDocumentTextResponse respostaComLinhas(String... linhas) {
        List<Block> blocks = Arrays.stream(linhas)
            .map(linha -> Block.builder().blockType(BlockType.LINE).text(linha).build())
            .toList();
        return DetectDocumentTextResponse.builder().blocks(blocks).build();
    }
}
