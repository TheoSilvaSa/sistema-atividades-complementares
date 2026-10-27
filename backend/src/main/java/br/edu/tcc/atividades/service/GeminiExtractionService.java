package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.config.GeminiProperties;
import br.edu.tcc.atividades.config.TextractProperties;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiExtractionService {

    private static final Set<String> CONECTIVOS_NOME = Set.of("DA", "DE", "DO", "DAS", "DOS", "E");
    private static final Set<String> SUFIXOS_NOME =
        Set.of("FILHO", "FILHA", "JUNIOR", "JR", "NETO", "NETA", "SOBRINHO", "SOBRINHA");
    private static final Set<String> TITULOS_NOME =
        Set.of("SR", "SRA", "DR", "DRA", "PROF", "PROFA", "PROFESSOR", "PROFESSORA", "ENG", "ENGA");
    private static final Set<Integer> STATUS_RETENTAVEIS = Set.of(429, 503, 504);

    private static final String PROMPT_TEMPLATE = """
        Voce e um sistema de extracao de dados estruturados de certificados de atividades \
        complementares academicas (cursos, palestras, workshops, monitorias etc).

        A seguir esta o texto bruto extraido via OCR de um certificado. Analise o texto e \
        extraia os seguintes campos, retornando SOMENTE um objeto JSON valido, sem nenhum \
        texto adicional antes ou depois:

        - nomeAluno: nome completo do aluno, participante ou concluinte mencionado no certificado (ou null se nao identificado).
        - confiancaNome: grau de confianca de 0 a 100 sobre o campo nomeAluno.
        - cargaHoraria: carga horaria total do certificado, em horas, como numero, mantendo as casas decimais escritas no certificado e sem arredondar (ex.: "113,5 horas" -> 113.5) (ou null se nao identificada).
        - confiancaCargaHoraria: grau de confianca de 0 a 100 sobre o campo cargaHoraria.
        - dataEvento: data de emissao ou conclusao do certificado, no formato ISO "YYYY-MM-DD" (ou null se nao identificada).
        - confiancaDataEvento: grau de confianca de 0 a 100 sobre o campo dataEvento.
        - confiancaGeral: grau de confianca geral de 0 a 100 sobre a extracao como um todo.

        Se um campo nao puder ser identificado com seguranca no texto, retorne null para o \
        valor e um numero baixo (entre 0 e 20) para a confianca correspondente.

        Texto do certificado:
        \"\"\"
        %s
        \"\"\"
        """;

    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
        "type", "OBJECT",
        "properties", Map.ofEntries(
            Map.entry("nomeAluno", Map.of("type", "STRING", "nullable", true)),
            Map.entry("confiancaNome", Map.of("type", "NUMBER")),
            Map.entry("cargaHoraria", Map.of("type", "NUMBER", "nullable", true)),
            Map.entry("confiancaCargaHoraria", Map.of("type", "NUMBER")),
            Map.entry("dataEvento", Map.of("type", "STRING", "nullable", true)),
            Map.entry("confiancaDataEvento", Map.of("type", "NUMBER")),
            Map.entry("confiancaGeral", Map.of("type", "NUMBER"))
        ),
        "required", List.of("confiancaNome", "confiancaCargaHoraria", "confiancaDataEvento", "confiancaGeral")
    );

    private final RestClient geminiRestClient;
    private final GeminiProperties geminiProperties;
    private final TextractProperties textractProperties;
    private final ObjectMapper objectMapper;
    private final ExecutorService executorTentativas = Executors.newVirtualThreadPerTaskExecutor();

    public TextractExtractionResult extrairCampos(String textoBruto, String nomeAlunoEsperado) {
        if (geminiProperties.apiKey() == null || geminiProperties.apiKey().isBlank()) {
            log.warn("Chave de API do Gemini nao configurada (app.gemini.api-key). Encaminhando protocolo para revisão manual.");
            return TextractExtractionResult.indisponivel();
        }

        Optional<GerarConteudoResposta> resposta = chamarGeminiComRetentativas(textoBruto);
        if (resposta.isEmpty()) {
            return TextractExtractionResult.indisponivel();
        }

        CamposExtraidos campos;
        try {
            campos = lerCampos(resposta.get());
        } catch (Exception ex) {
            log.warn("Falha ao extrair dados via Gemini ({}): {}. Encaminhando protocolo para revisão manual.",
                ex.getClass().getSimpleName(), ex.getMessage(), ex);
            return TextractExtractionResult.indisponivel();
        }

        LocalDate dataEvento = parseData(campos.dataEvento());
        BigDecimal confiancaGeral = Objects.requireNonNullElse(campos.confiancaGeral(), BigDecimal.ZERO);
        Integer cargaHoraria = truncarHoras(campos.cargaHoraria());
        MotivoRevisao motivoRevisao = avaliarGatilhos(confiancaGeral, cargaHoraria, nomeAlunoEsperado, campos.nomeAluno());

        log.info("Extração Gemini concluída: nomeAluno=[{}]({}%), cargaHoraria={}h (lida {}h)({}%), dataEvento={}({}%), confiancaGeral={}%, motivoRevisao={}",
            campos.nomeAluno(), campos.confiancaNome(), cargaHoraria, campos.cargaHoraria(), campos.confiancaCargaHoraria(),
            dataEvento, campos.confiancaDataEvento(), confiancaGeral, motivoRevisao);

        return new TextractExtractionResult(
            campos.nomeAluno(), campos.confiancaNome(),
            cargaHoraria, campos.confiancaCargaHoraria(),
            dataEvento, campos.confiancaDataEvento(),
            confiancaGeral, motivoRevisao);
    }

    private Optional<GerarConteudoResposta> chamarGeminiComRetentativas(String textoBruto) {
        GerarConteudoRequisicao requisicao = new GerarConteudoRequisicao(
            List.of(new Conteudo(List.of(new ParteTexto(PROMPT_TEMPLATE.formatted(textoBruto))))),
            new GenerationConfig("application/json", RESPONSE_SCHEMA));

        long inicio = System.nanoTime();
        long prazo = inicio + TimeUnit.MILLISECONDS.toNanos(geminiProperties.totalTimeoutMs());
        int maxTentativas = geminiProperties.maxAttempts();
        String principal = geminiProperties.model();
        String reserva = StringUtils.hasText(geminiProperties.fallbackModel())
            && !geminiProperties.fallbackModel().equals(principal) ? geminiProperties.fallbackModel() : null;
        String modelo = principal;
        long backoffMs = geminiProperties.backoffInitialMs();
        long esperaMs = 0;

        for (int tentativa = 1; tentativa <= maxTentativas; tentativa++) {
            if (restanteMs(prazo) - esperaMs < geminiProperties.minAttemptMs()) {
                return desistir("orçamento de tempo esgotado", tentativa - 1, inicio);
            }
            if (!aguardar(esperaMs)) {
                return desistir("thread interrompida", tentativa - 1, inicio);
            }

            long inicioTentativa = System.nanoTime();
            long limiteMs = Math.min(geminiProperties.readTimeoutMs(), restanteMs(prazo));
            try {
                GerarConteudoResposta resposta = executarTentativa(modelo, requisicao, limiteMs);
                log.info("Gemini tentativa {}/{} modelo={} resultado=200 duracao={}ms decorrido={}ms",
                    tentativa, maxTentativas, modelo, decorridoMs(inicioTentativa), decorridoMs(inicio));
                return Optional.of(resposta);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return desistir("thread interrompida", tentativa, inicio);
            } catch (Exception ex) {
                Falha falha = classificar(ex);
                log.warn("Gemini tentativa {}/{} modelo={} resultado={} duracao={}ms decorrido={}ms",
                    tentativa, maxTentativas, modelo, falha.rotulo(), decorridoMs(inicioTentativa), decorridoMs(inicio));
                log.debug("Detalhe da falha na tentativa {} do Gemini", tentativa, ex);
                if (!falha.retentavel() && !modelo.equals(reserva)) {
                    return desistir("erro não recuperável (" + falha.rotulo() + ")", tentativa, inicio);
                }
                if (!falha.retentavel()) {
                    log.warn("Modelo reserva {} descartado nesta extração após erro não recuperável ({}).",
                        reserva, falha.rotulo());
                    reserva = null;
                }

                if (reserva != null && modelo.equals(principal)) {
                    modelo = reserva;
                    esperaMs = 0;
                } else {
                    long retryAfterMs = modelo.equals(principal) ? falha.retryAfterMs() : 0;
                    modelo = principal;
                    esperaMs = Math.max(backoffMs, retryAfterMs);
                    backoffMs *= 2;
                }
            }
        }
        return desistir("limite de tentativas atingido", maxTentativas, inicio);
    }

    private GerarConteudoResposta executarTentativa(String modelo, GerarConteudoRequisicao requisicao, long limiteMs)
            throws Exception {
        Future<GerarConteudoResposta> futuro = executorTentativas.submit(() -> geminiRestClient.post()
            .uri("/{model}:generateContent?key={apiKey}", modelo, geminiProperties.apiKey())
            .contentType(MediaType.APPLICATION_JSON)
            .body(requisicao)
            .retrieve()
            .body(GerarConteudoResposta.class));
        try {
            return futuro.get(limiteMs, TimeUnit.MILLISECONDS);
        } catch (ExecutionException ex) {
            throw ex.getCause() instanceof Exception causa ? causa : ex;
        } finally {
            futuro.cancel(true);
        }
    }

    private Falha classificar(Exception ex) {
        if (ex instanceof TimeoutException || causadaPorTimeoutDeLeitura(ex)) {
            return new Falha("timeout", true, 0);
        }
        if (ex instanceof RestClientResponseException resposta) {
            int status = resposta.getStatusCode().value();
            return new Falha(String.valueOf(status), STATUS_RETENTAVEIS.contains(status), retryAfterMs(resposta));
        }
        return new Falha(ex.getClass().getSimpleName(), false, 0);
    }

    private boolean causadaPorTimeoutDeLeitura(Throwable ex) {
        for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
            if (causa instanceof HttpTimeoutException && !(causa instanceof HttpConnectTimeoutException)) {
                return true;
            }
        }
        return false;
    }

    private long retryAfterMs(RestClientResponseException resposta) {
        String valor = resposta.getResponseHeaders() == null
            ? null
            : resposta.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        if (valor == null) {
            return 0;
        }
        try {
            return TimeUnit.SECONDS.toMillis(Long.parseLong(valor.trim()));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private boolean aguardar(long esperaMs) {
        try {
            Thread.sleep(esperaMs);
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private Optional<GerarConteudoResposta> desistir(String motivo, int tentativas, long inicio) {
        log.warn("Gemini indisponível: {} após {} tentativa(s) em {}ms. Encaminhando protocolo para revisão manual.",
            motivo, tentativas, decorridoMs(inicio));
        return Optional.empty();
    }

    private long restanteMs(long prazo) {
        return TimeUnit.NANOSECONDS.toMillis(prazo - System.nanoTime());
    }

    private long decorridoMs(long inicio) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - inicio);
    }

    private CamposExtraidos lerCampos(GerarConteudoResposta resposta) throws Exception {
        String jsonExtraido = extrairTextoDaResposta(resposta);
        log.debug("Resposta bruta do Gemini: {}", jsonExtraido);
        return objectMapper.readValue(jsonExtraido, CamposExtraidos.class);
    }

    private String extrairTextoDaResposta(GerarConteudoResposta resposta) {
        if (resposta == null || resposta.candidates() == null || resposta.candidates().isEmpty()) {
            throw new IllegalStateException("Resposta do Gemini não contém candidatos.");
        }
        Candidato primeiro = resposta.candidates().get(0);
        if (primeiro.content() == null || primeiro.content().parts() == null || primeiro.content().parts().isEmpty()) {
            throw new IllegalStateException("Resposta do Gemini não contém conteúdo de texto.");
        }
        return primeiro.content().parts().get(0).text();
    }

    private Integer truncarHoras(BigDecimal horas) {
        if (horas == null) {
            return null;
        }
        try {
            return horas.setScale(0, RoundingMode.FLOOR).intValueExact();
        } catch (ArithmeticException ex) {
            log.debug("Carga horária retornada pelo Gemini fora do intervalo esperado: {}", horas);
            return null;
        }
    }

    private LocalDate parseData(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(texto.trim());
        } catch (DateTimeParseException ex) {
            log.debug("Data retornada pelo Gemini em formato inesperado: \"{}\"", texto);
            return null;
        }
    }

    private MotivoRevisao avaliarGatilhos(BigDecimal confiancaGeral, Integer cargaHoraria,
                                           String nomeAlunoEsperado, String nomeAlunoExtraido) {
        if (confiancaGeral.compareTo(BigDecimal.valueOf(textractProperties.minConfidence())) < 0) {
            return MotivoRevisao.BAIXA_CONFIANCA_OCR;
        }
        if (cargaHoraria == null) {
            return MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA;
        }
        if (nomeAlunoEsperado != null && divergeDosDadosDoAluno(nomeAlunoEsperado, nomeAlunoExtraido)) {
            return MotivoRevisao.DIVERGENCIA_DADOS_ALUNO;
        }
        return null;
    }

    private boolean divergeDosDadosDoAluno(String nomeAlunoEsperado, String nomeAlunoExtraido) {
        if (nomeAlunoExtraido == null || nomeAlunoExtraido.isBlank()) {
            return false;
        }
        List<String> tokensEsperado = tokenizarNome(nomeAlunoEsperado);
        List<String> tokensExtraido = tokenizarNome(nomeAlunoExtraido);
        if (tokensEsperado.isEmpty() || tokensExtraido.isEmpty()) {
            return false;
        }
        if (!tokensEsperado.get(0).equals(tokensExtraido.get(0))) {
            return true;
        }
        Set<String> sobrenomesEsperado = sobrenomesIdentificadores(tokensEsperado);
        if (sobrenomesEsperado.isEmpty()) {
            return false;
        }
        return sobrenomesIdentificadores(tokensExtraido).stream().noneMatch(sobrenomesEsperado::contains);
    }

    private Set<String> sobrenomesIdentificadores(List<String> tokens) {
        return tokens.stream()
            .skip(1)
            .filter(token -> token.length() > 1)
            .filter(token -> !SUFIXOS_NOME.contains(token))
            .collect(Collectors.toSet());
    }

    private List<String> tokenizarNome(String nome) {
        List<String> tokens = Arrays.stream(normalizar(nome).replaceAll("['’]", "").split("[^A-Z]+"))
            .filter(token -> !token.isBlank())
            .filter(token -> !CONECTIVOS_NOME.contains(token))
            .toList();
        int inicio = 0;
        while (inicio < tokens.size() && TITULOS_NOME.contains(tokens.get(inicio))) {
            inicio++;
        }
        return tokens.subList(inicio, tokens.size());
    }

    private String normalizar(String texto) {
        return removerAcentos(texto).trim().toUpperCase(Locale.ROOT);
    }

    private String removerAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    record Falha(String rotulo, boolean retentavel, long retryAfterMs) {
    }

    record GerarConteudoRequisicao(List<Conteudo> contents, GenerationConfig generationConfig) {
    }

    record Conteudo(List<ParteTexto> parts) {
    }

    record ParteTexto(String text) {
    }

    record GenerationConfig(String responseMimeType, Object responseSchema) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GerarConteudoResposta(List<Candidato> candidates) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candidato(ConteudoResposta content) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ConteudoResposta(List<ParteResposta> parts) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ParteResposta(String text) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CamposExtraidos(
        String nomeAluno,
        BigDecimal confiancaNome,
        BigDecimal cargaHoraria,
        BigDecimal confiancaCargaHoraria,
        String dataEvento,
        BigDecimal confiancaDataEvento,
        BigDecimal confiancaGeral
    ) {
    }
}
