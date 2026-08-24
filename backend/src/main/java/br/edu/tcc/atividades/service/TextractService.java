package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import br.edu.tcc.atividades.config.TextractProperties;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.AnalyzeDocumentRequest;
import software.amazon.awssdk.services.textract.model.AnalyzeDocumentResponse;
import software.amazon.awssdk.services.textract.model.Block;
import software.amazon.awssdk.services.textract.model.BlockType;
import software.amazon.awssdk.services.textract.model.Document;
import software.amazon.awssdk.services.textract.model.FeatureType;
import software.amazon.awssdk.services.textract.model.QueriesConfig;
import software.amazon.awssdk.services.textract.model.Query;
import software.amazon.awssdk.services.textract.model.RelationshipType;

@Slf4j
@Service
@RequiredArgsConstructor
public class TextractService {

    private static final String ALIAS_NOME_ALUNO = "NOME_ALUNO";
    private static final String ALIAS_CARGA_HORARIA = "CARGA_HORARIA";
    private static final String ALIAS_DATA_EVENTO = "DATA_EVENTO";
    private static final String CONTENT_TYPE_PDF = "application/pdf";

    private static final Pattern DIGITOS = Pattern.compile("\\d+");
    private static final List<DateTimeFormatter> FORMATOS_DATA = List.of(
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy")
    );

    private final TextractClient textractClient;
    private final TextractProperties textractProperties;
    private final PdfConversaoService pdfConversaoService;

    public TextractExtractionResult analisarDocumento(byte[] conteudo, String contentType, String nomeAlunoEsperado) {
        byte[] conteudoParaAnalise = CONTENT_TYPE_PDF.equalsIgnoreCase(contentType)
            ? pdfConversaoService.converterPrimeiraPaginaParaPng(conteudo)
            : conteudo;

        AnalyzeDocumentResponse response;
        try {
            response = textractClient.analyzeDocument(montarRequisicao(conteudoParaAnalise));
        } catch (SdkException ex) {
            log.warn("Falha ao chamar o Amazon Textract ({}): {}. Encaminhando protocolo para revisão manual.",
                ex.getClass().getSimpleName(), ex.getMessage(), ex);
            return TextractExtractionResult.indisponivel();
        }

        Map<String, Block> blocksPorId = response.blocks().stream()
            .collect(Collectors.toMap(Block::id, Function.identity()));

        RespostaQuery nomeAluno = extrairResposta(response.blocks(), blocksPorId, ALIAS_NOME_ALUNO);
        RespostaQuery cargaHoraria = extrairResposta(response.blocks(), blocksPorId, ALIAS_CARGA_HORARIA);
        RespostaQuery dataEvento = extrairResposta(response.blocks(), blocksPorId, ALIAS_DATA_EVENTO);

        LocalDate dataEventoExtraida = parseData(dataEvento != null ? dataEvento.texto() : null);
        Integer cargaHorariaDeclarada = parseCargaHoraria(cargaHoraria != null ? cargaHoraria.texto() : null);
        BigDecimal confiancaOcr = calcularConfiancaMedia(nomeAluno, cargaHoraria, dataEvento);

        MotivoRevisao motivoRevisao = avaliarGatilhos(confiancaOcr, cargaHorariaDeclarada, nomeAlunoEsperado, nomeAluno);

        log.info("OCR concluído: nomeAluno=[{}], cargaHoraria={}h, dataEvento={}, confiancaOcr={}%, motivoRevisao={}",
            nomeAluno != null ? nomeAluno.texto() : null, cargaHorariaDeclarada, dataEventoExtraida,
            confiancaOcr, motivoRevisao);

        return new TextractExtractionResult(dataEventoExtraida, cargaHorariaDeclarada, confiancaOcr, motivoRevisao);
    }

    private AnalyzeDocumentRequest montarRequisicao(byte[] conteudo) {
        return AnalyzeDocumentRequest.builder()
            .document(Document.builder().bytes(SdkBytes.fromByteArray(conteudo)).build())
            .featureTypes(FeatureType.QUERIES)
            .queriesConfig(QueriesConfig.builder()
                .queries(List.of(
                    // Textos de query em ASCII puro: o Textract (AnalyzeDocument/QUERIES) rejeita
                    // caracteres acentuados com InvalidParameterException (HTTP 400).
                    Query.builder()
                        .text("Qual e o nome do aluno?")
                        .alias(ALIAS_NOME_ALUNO)
                        .pages(List.of("1"))
                        .build(),
                    Query.builder()
                        .text("Qual e a carga horaria?")
                        .alias(ALIAS_CARGA_HORARIA)
                        .pages(List.of("1"))
                        .build(),
                    Query.builder()
                        .text("Qual e a data de conclusao?")
                        .alias(ALIAS_DATA_EVENTO)
                        .pages(List.of("1"))
                        .build()
                ))
                .build())
            .build();
    }

    private RespostaQuery extrairResposta(List<Block> blocks, Map<String, Block> blocksPorId, String alias) {
        Block queryBlock = blocks.stream()
            .filter(bloco -> bloco.blockType() == BlockType.QUERY)
            .filter(bloco -> alias.equals(bloco.query().alias()))
            .findFirst()
            .orElse(null);

        if (queryBlock == null) {
            log.debug("Query Textract [{}]: bloco QUERY não encontrado na resposta.", alias);
            return null;
        }

        Block respostaBlock = queryBlock.relationships().stream()
            .filter(relacionamento -> relacionamento.type() == RelationshipType.ANSWER)
            .flatMap(relacionamento -> relacionamento.ids().stream())
            .map(blocksPorId::get)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);

        if (respostaBlock == null) {
            log.debug("Query Textract [{}]: nenhuma resposta (ANSWER) encontrada para esta pergunta no documento.", alias);
            return null;
        }

        log.debug("Query Textract [{}]: texto=\"{}\", confianca={}%", alias, respostaBlock.text(), respostaBlock.confidence());
        return new RespostaQuery(respostaBlock.text(), respostaBlock.confidence());
    }

    private LocalDate parseData(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        for (DateTimeFormatter formatter : FORMATOS_DATA) {
            try {
                return LocalDate.parse(texto.trim(), formatter);
            } catch (DateTimeParseException ignored) {
                continue;
            }
        }
        return null;
    }

    private Integer parseCargaHoraria(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        Matcher matcher = DIGITOS.matcher(texto);
        return matcher.find() ? Integer.parseInt(matcher.group()) : null;
    }

    private BigDecimal calcularConfiancaMedia(RespostaQuery... respostas) {
        List<Float> confiancas = Arrays.stream(respostas)
            .filter(Objects::nonNull)
            .map(RespostaQuery::confianca)
            .filter(Objects::nonNull)
            .toList();

        if (confiancas.isEmpty()) {
            return BigDecimal.ZERO;
        }

        double media = confiancas.stream().mapToDouble(Float::doubleValue).average().orElse(0.0);
        return BigDecimal.valueOf(media).setScale(2, RoundingMode.HALF_UP);
    }

    private MotivoRevisao avaliarGatilhos(BigDecimal confiancaOcr, Integer cargaHorariaDeclarada,
                                           String nomeAlunoEsperado, RespostaQuery nomeAlunoExtraido) {
        if (confiancaOcr.compareTo(BigDecimal.valueOf(textractProperties.minConfidence())) < 0) {
            return MotivoRevisao.BAIXA_CONFIANCA_OCR;
        }
        if (cargaHorariaDeclarada == null) {
            return MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA;
        }
        if (nomeAlunoEsperado != null && divergeDosDadosDoAluno(nomeAlunoEsperado, nomeAlunoExtraido)) {
            return MotivoRevisao.DIVERGENCIA_DADOS_ALUNO;
        }
        return null;
    }

    private boolean divergeDosDadosDoAluno(String nomeAlunoEsperado, RespostaQuery nomeAlunoExtraido) {
        if (nomeAlunoExtraido == null || nomeAlunoExtraido.texto() == null || nomeAlunoExtraido.texto().isBlank()) {
            return false;
        }
        String esperado = normalizar(nomeAlunoEsperado);
        String extraido = normalizar(nomeAlunoExtraido.texto());
        return !extraido.contains(esperado) && !esperado.contains(extraido);
    }

    private String normalizar(String texto) {
        String semAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcentos.trim().toUpperCase(Locale.ROOT);
    }

    private record RespostaQuery(String texto, Float confianca) {
    }
}
