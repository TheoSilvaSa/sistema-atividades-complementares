package br.edu.tcc.atividades.service;

import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextRequest;
import software.amazon.awssdk.services.textract.model.DetectDocumentTextResponse;
import software.amazon.awssdk.services.textract.model.Document;

@Slf4j
@Service
@RequiredArgsConstructor
public class TextractService {

    private static final String CONTENT_TYPE_PDF = "application/pdf";

    private final TextractClient textractClient;
    private final PdfConversaoService pdfConversaoService;
    private final GeminiExtractionService geminiExtractionService;

    public TextractExtractionResult analisarDocumento(byte[] conteudo, String contentType, String nomeAlunoEsperado) {
        String textoBruto;
        try {
            textoBruto = detectarTexto(conteudo, contentType);
        } catch (SdkException ex) {
            log.warn("Falha ao chamar o Amazon Textract ({}): {}. Encaminhando protocolo para revisão manual.",
                ex.getClass().getSimpleName(), ex.getMessage(), ex);
            return TextractExtractionResult.indisponivel();
        }

        log.debug("Texto bruto extraído via Textract DetectDocumentText ({} caracteres).", textoBruto.length());

        return geminiExtractionService.extrairCampos(textoBruto, nomeAlunoEsperado);
    }

    String detectarTexto(byte[] conteudo, String contentType) {
        byte[] conteudoParaAnalise = CONTENT_TYPE_PDF.equalsIgnoreCase(contentType)
            ? pdfConversaoService.converterPrimeiraPaginaParaPng(conteudo)
            : conteudo;

        DetectDocumentTextResponse response = textractClient.detectDocumentText(DetectDocumentTextRequest.builder()
            .document(Document.builder().bytes(SdkBytes.fromByteArray(conteudoParaAnalise)).build())
            .build());

        return response.blocks().stream()
            .filter(bloco -> bloco.blockType() == BlockType.LINE)
            .map(Block::text)
            .collect(Collectors.joining("\n"));
    }
}
