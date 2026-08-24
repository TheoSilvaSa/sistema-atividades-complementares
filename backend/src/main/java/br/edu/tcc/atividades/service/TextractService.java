package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
        DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd")
    );

    private static final Pattern DATA_EXTENSO = Pattern.compile(
        "(\\d{1,2})\\s+de\\s+([a-z]+)\\s+de\\s+(\\d{4})", Pattern.CASE_INSENSITIVE);

    private static final Map<String, Integer> MESES_PT = Map.ofEntries(
        Map.entry("janeiro", 1), Map.entry("fevereiro", 2), Map.entry("marco", 3),
        Map.entry("abril", 4), Map.entry("maio", 5), Map.entry("junho", 6),
        Map.entry("julho", 7), Map.entry("agosto", 8), Map.entry("setembro", 9),
        Map.entry("outubro", 10), Map.entry("novembro", 11), Map.entry("dezembro", 12)
    );

    private static final Set<String> CONECTIVOS_NOME = Set.of("DA", "DE", "DO", "DAS", "DOS", "E");
    private static final double LIMIAR_SIMILARIDADE_NOME = 0.5;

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

        String nomeAlunoDetectado = nomeAluno != null ? nomeAluno.texto() : null;
        Integer cargaHorariaDeclarada = parseCargaHoraria(cargaHoraria != null ? cargaHoraria.texto() : null);
        LocalDate dataEventoExtraida = parseData(dataEvento != null ? dataEvento.texto() : null);

        BigDecimal confiancaNome = confianca(nomeAluno);
        BigDecimal confiancaCargaHoraria = confianca(cargaHoraria);
        BigDecimal confiancaDataEvento = confianca(dataEvento);
        BigDecimal confiancaOcr = calcularConfiancaMedia(nomeAluno, cargaHoraria, dataEvento);

        MotivoRevisao motivoRevisao = avaliarGatilhos(confiancaOcr, cargaHorariaDeclarada, nomeAlunoEsperado, nomeAluno);

        log.info("OCR concluído: nomeAluno=[{}]({}%), cargaHoraria={}h({}%), dataEvento={}({}%), confiancaOcr={}%, motivoRevisao={}",
            nomeAlunoDetectado, confiancaNome, cargaHorariaDeclarada, confiancaCargaHoraria,
            dataEventoExtraida, confiancaDataEvento, confiancaOcr, motivoRevisao);

        return new TextractExtractionResult(
            nomeAlunoDetectado, confiancaNome,
            cargaHorariaDeclarada, confiancaCargaHoraria,
            dataEventoExtraida, confiancaDataEvento,
            confiancaOcr, motivoRevisao);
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
                        .text("Qual e a duracao ou carga horaria em horas?")
                        .alias(ALIAS_CARGA_HORARIA)
                        .pages(List.of("1"))
                        .build(),
                    Query.builder()
                        .text("Qual e a data de emissao ou conclusao?")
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
        String limpo = texto.trim();
        for (DateTimeFormatter formatter : FORMATOS_DATA) {
            try {
                return LocalDate.parse(limpo, formatter);
            } catch (DateTimeParseException ignored) {
                continue;
            }
        }
        return parseDataPorExtenso(limpo);
    }

    private LocalDate parseDataPorExtenso(String texto) {
        Matcher matcher = DATA_EXTENSO.matcher(removerAcentos(texto));
        if (!matcher.find()) {
            return null;
        }
        Integer mes = MESES_PT.get(matcher.group(2).toLowerCase(Locale.ROOT));
        if (mes == null) {
            return null;
        }
        try {
            return LocalDate.of(Integer.parseInt(matcher.group(3)), mes, Integer.parseInt(matcher.group(1)));
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private Integer parseCargaHoraria(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        Matcher matcher = DIGITOS.matcher(texto);
        return matcher.find() ? Integer.parseInt(matcher.group()) : null;
    }

    private BigDecimal confianca(RespostaQuery resposta) {
        if (resposta == null || resposta.confianca() == null) {
            return null;
        }
        return BigDecimal.valueOf(resposta.confianca()).setScale(2, RoundingMode.HALF_UP);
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
        Set<String> tokensEsperado = tokenizarNome(nomeAlunoEsperado);
        Set<String> tokensExtraido = tokenizarNome(nomeAlunoExtraido.texto());
        if (tokensEsperado.isEmpty() || tokensExtraido.isEmpty()) {
            return false;
        }
        Set<String> intersecao = new HashSet<>(tokensEsperado);
        intersecao.retainAll(tokensExtraido);
        int tokensDoMenor = Math.min(tokensEsperado.size(), tokensExtraido.size());
        double similaridade = (double) intersecao.size() / tokensDoMenor;
        return similaridade < LIMIAR_SIMILARIDADE_NOME;
    }

    private Set<String> tokenizarNome(String nome) {
        return Arrays.stream(normalizar(nome).split("\\s+"))
            .filter(token -> !token.isBlank())
            .filter(token -> !CONECTIVOS_NOME.contains(token))
            .collect(Collectors.toSet());
    }

    private String normalizar(String texto) {
        return removerAcentos(texto).trim().toUpperCase(Locale.ROOT);
    }

    private String removerAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    private record RespostaQuery(String texto, Float confianca) {
    }
}
