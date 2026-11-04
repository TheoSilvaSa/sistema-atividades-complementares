package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.dto.request.UploadCertificadoRequest;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.LogAuditoriaRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.S3Service;
import br.edu.tcc.atividades.service.TextractExtractionResult;
import br.edu.tcc.atividades.service.TextractService;

/**
 * Sem @Transactional na classe: as aprovações precisam de transações reais e concorrentes. A barreira em findByEmail
 * faz as duas requisições passarem juntas pela checagem de status. Depois da última leitura do saldo, o spy segura
 * cada aprovação até a outra também ter lido, por no máximo PAUSA_DEPOIS_DO_SALDO_MS: sem o lock, as duas leem o mesmo
 * saldo; com o lock, a primeira esgota a pausa e confirma, e só então a segunda lê.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class SaldoAlunoConcorrenteIntegrationTest {

    private static final long PAUSA_DEPOIS_DO_SALDO_MS = 1500;
    private static final long PAUSA_SEM_BLOQUEIO_MS = 4000;
    private static final String TITULO_APROVADO = "Certificado aprovado";
    private static final String TITULO_REGISTRADO = "Certificado registrado";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private DocumentoRepository documentoRepository;

    @Autowired
    private NotificacaoRepository notificacaoRepository;

    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoSpyBean
    private UsuarioRepository usuarioRepository;

    @MockitoSpyBean
    private ProtocoloRepository protocoloRepository;

    @MockitoBean
    private S3Service s3Service;

    @MockitoBean
    private TextractService textractService;

    private final List<Long> cursos = new ArrayList<>();
    private final List<Long> categorias = new ArrayList<>();
    private final List<Long> usuarios = new ArrayList<>();
    private final AtomicInteger pausasEsgotadas = new AtomicInteger();

    private Usuario coordenadorA;
    private Usuario coordenadorB;

    @BeforeEach
    void setUp() {
        coordenadorA = salvarCoordenador();
        coordenadorB = salvarCoordenador();
        when(s3Service.extrairExtensao(any())).thenReturn("pdf");
        when(s3Service.copiarParaProcessados(any(), any(), any(), any(), any())).thenReturn("processados/saldo.pdf");
    }

    @AfterEach
    void limparDados() {
        usuarios.forEach(id -> {
            jdbcTemplate.update("delete from notificacao where usuario_id = ?", id);
            jdbcTemplate.update("delete from log_auditoria where protocolo_id in (select id from protocolo where aluno_id = ?)", id);
            jdbcTemplate.update("delete from documento where protocolo_id in (select id from protocolo where aluno_id = ?)", id);
            jdbcTemplate.update("delete from protocolo where aluno_id = ?", id);
            jdbcTemplate.update("delete from log_usuario where usuario_alvo_id = ?", id);
        });
        usuarios.forEach(id -> jdbcTemplate.update("delete from usuario where id = ?", id));
        categorias.forEach(id -> jdbcTemplate.update("delete from categoria_atividade where id = ?", id));
        cursos.forEach(id -> jdbcTemplate.update("delete from curso where id = ?", id));
    }

    @Test
    void aprovacoesSimultaneasNaMesmaCategoria_naoDevemUltrapassarOTeto() throws Exception {
        Usuario aluno = salvarAluno(salvarCurso(200));
        CategoriaAtividade categoria = salvarCategoria(10);
        Protocolo primeiro = salvarProtocolo(aluno, categoria, 10);
        Protocolo segundo = salvarProtocolo(aluno, categoria, 10);

        assertThat(aprovarAoMesmoTempo(primeiro, segundo)).containsExactly(200, 200);

        assertThat(horasAprovadasDoAluno(aluno)).isEqualByComparingTo("10");
        assertUmaAprovacaoCheiaEOutraSemHoras(primeiro, segundo, "o limite de horas dessa categoria já foi atingido");
    }

    @Test
    void aprovacoesSimultaneasEmCategoriasDiferentes_naoDevemUltrapassarACargaDoCurso() throws Exception {
        Usuario aluno = salvarAluno(salvarCurso(10));
        Protocolo primeiro = salvarProtocolo(aluno, salvarCategoria(100), 10);
        Protocolo segundo = salvarProtocolo(aluno, salvarCategoria(100), 10);

        assertThat(aprovarAoMesmoTempo(primeiro, segundo)).containsExactly(200, 200);

        assertThat(horasAprovadasDoAluno(aluno)).isEqualByComparingTo("10");
        assertUmaAprovacaoCheiaEOutraSemHoras(primeiro, segundo, "Você já completou a carga horária exigida");
    }

    @Test
    void aprovacao_comLockPresoPorOutraTransacao_deveResponder409SemGravarNada() throws Exception {
        Usuario aluno = salvarAluno(salvarCurso(200));
        Protocolo protocolo = salvarProtocolo(aluno, salvarCategoria(100), 10);

        MockHttpServletResponse resposta;
        try (Connection detentor = dataSource.getConnection()) {
            detentor.setAutoCommit(false);
            try (Statement comando = detentor.createStatement()) {
                comando.execute("select id from usuario where id = " + aluno.getId() + " for no key update");
            }
            resposta = decidir(protocolo, coordenadorA);
            detentor.rollback();
        }

        assertThat(resposta.getStatus()).isEqualTo(409);
        JsonNode corpo = objectMapper.readTree(resposta.getContentAsString(StandardCharsets.UTF_8));
        assertThat(corpo.path("codigo").asText()).isEqualTo("DECISAO_EM_ANDAMENTO");
        assertThat(corpo.path("detail").asText())
            .isEqualTo("Outra decisão deste aluno está em andamento. Tente novamente em instantes.");
        assertThat(jdbcTemplate.queryForObject("select status from protocolo where id = ?", String.class, protocolo.getId()))
            .isEqualTo("AGUARDANDO_AUDITORIA");
        assertThat(jdbcTemplate.queryForObject("select versao from protocolo where id = ?", Long.class, protocolo.getId())).isZero();
        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).isEmpty();
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId())).isEmpty();
        verify(s3Service, never()).copiarParaProcessados(any(), any(), any(), any(), any());

        assertThat(decidir(protocolo, coordenadorA).getStatus()).isEqualTo(200);
    }

    @Test
    void aprovacoesDeAlunosDiferentes_naoDevemSeBloquear() throws Exception {
        CategoriaAtividade categoria = salvarCategoria(10);
        Curso curso = salvarCurso(200);
        Protocolo primeiro = salvarProtocolo(salvarAluno(curso), categoria, 10);
        Protocolo segundo = salvarProtocolo(salvarAluno(curso), categoria, 10);

        assertThat(aprovarAoMesmoTempo(primeiro, segundo, PAUSA_SEM_BLOQUEIO_MS)).containsExactly(200, 200);

        assertThat(pausasEsgotadas).hasValue(0);
        assertThat(horasAproveitadas(primeiro)).isEqualByComparingTo("10");
        assertThat(horasAproveitadas(segundo)).isEqualByComparingTo("10");
    }

    @Test
    void envioDeCertificadoDoMesmoAluno_naoDeveEsperarAAprovacao() throws Exception {
        Usuario aluno = salvarAluno(salvarCurso(200));
        CategoriaAtividade categoria = salvarCategoria(100);
        Protocolo protocolo = salvarProtocolo(aluno, categoria, 10);
        when(s3Service.calcularHashSha256(any())).thenReturn("hash-envio-" + sufixo());
        when(s3Service.uploadParaProcessar(any(), any(), any())).thenReturn("a-processar/envio.pdf");
        when(textractService.analisarDocumento(any(), any(), any())).thenReturn(TextractExtractionResult.indisponivel());

        DuranteAprovacao resultado = duranteAprovacao(protocolo, PAUSA_SEM_BLOQUEIO_MS, () -> enviarCertificado(aluno, categoria));

        assertThat(resultado.terminouComLockPreso()).isTrue();
        assertThat(resultado.statusDaAcao()).isEqualTo(201);
        assertThat(resultado.statusDaAprovacao()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("select count(*) from protocolo where aluno_id = ?", Long.class, aluno.getId())).isEqualTo(2L);
    }

    @Test
    void rejeicaoDeOutroProtocoloDoMesmoAluno_naoDeveEsperarAAprovacao() throws Exception {
        Usuario aluno = salvarAluno(salvarCurso(200));
        CategoriaAtividade categoria = salvarCategoria(100);
        Protocolo aprovado = salvarProtocolo(aluno, categoria, 10);
        Protocolo rejeitado = salvarProtocolo(aluno, categoria, 10);

        DuranteAprovacao resultado = duranteAprovacao(aprovado, PAUSA_SEM_BLOQUEIO_MS,
            () -> decidir(rejeitado, coordenadorB, AcaoAuditoria.REJEITAR, "Documento ilegível").getStatus());

        assertThat(resultado.terminouComLockPreso()).isTrue();
        assertThat(resultado.statusDaAcao()).isEqualTo(200);
        assertThat(resultado.statusDaAprovacao()).isEqualTo(200);
        assertThat(horasAproveitadas(aprovado)).isEqualByComparingTo("10");
        assertThat(notificacaoRepository.findByProtocoloId(rejeitado.getId())).hasSize(1);
    }

    @Test
    void inativacaoDoAluno_deveEsperarAAprovacaoEDepoisValer() throws Exception {
        Usuario aluno = salvarAluno(salvarCurso(200));
        Protocolo protocolo = salvarProtocolo(aluno, salvarCategoria(100), 10);
        String token = jwtTokenProvider.gerarToken(coordenadorB.getEmail(), coordenadorB.getRole());

        DuranteAprovacao resultado = duranteAprovacao(protocolo, PAUSA_DEPOIS_DO_SALDO_MS,
            () -> mockMvc.perform(post("/api/coordenacao/alunos/{id}/inativar", aluno.getId())
                    .header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getStatus());

        assertThat(resultado.terminouComLockPreso()).isFalse();
        assertThat(resultado.statusDaAcao()).isEqualTo(200);
        assertThat(resultado.statusDaAprovacao()).isEqualTo(200);
        assertThat(horasAproveitadas(protocolo)).isEqualByComparingTo("10");
        assertThat(jdbcTemplate.queryForObject("select ativo from usuario where id = ?", Boolean.class, aluno.getId())).isFalse();
    }

    private void assertUmaAprovacaoCheiaEOutraSemHoras(Protocolo primeiro, Protocolo segundo, String mensagemSemHoras) {
        BigDecimal horasDoPrimeiro = horasAproveitadas(primeiro);
        Protocolo cheio = horasDoPrimeiro.signum() > 0 ? primeiro : segundo;
        Protocolo semHoras = cheio == primeiro ? segundo : primeiro;

        assertThat(horasAproveitadas(cheio)).isEqualByComparingTo("10");
        assertThat(horasAproveitadas(semHoras)).isEqualByComparingTo("0");
        assertThat(notificacaoRepository.findByProtocoloId(cheio.getId())).extracting(Notificacao::getTitulo)
            .containsExactly(TITULO_APROVADO);
        assertThat(notificacaoRepository.findByProtocoloId(semHoras.getId())).singleElement().satisfies(notificacao -> {
            assertThat(notificacao.getTitulo()).isEqualTo(TITULO_REGISTRADO);
            assertThat(notificacao.getMensagem()).contains(mensagemSemHoras);
        });
    }

    private List<Integer> aprovarAoMesmoTempo(Protocolo primeiro, Protocolo segundo) throws Exception {
        return aprovarAoMesmoTempo(primeiro, segundo, PAUSA_DEPOIS_DO_SALDO_MS);
    }

    private List<Integer> aprovarAoMesmoTempo(Protocolo primeiro, Protocolo segundo, long pausaMs) throws Exception {
        CyclicBarrier barreira = new CyclicBarrier(2);
        Answer<?> usuarioReal = mockingDetails(usuarioRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocacao -> {
            barreira.await(10, TimeUnit.SECONDS);
            return usuarioReal.answer(invocacao);
        }).when(usuarioRepository).findByEmail(any());

        CountDownLatch leituras = new CountDownLatch(2);
        Answer<?> protocoloReal = mockingDetails(protocoloRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocacao -> {
            Object saldo = protocoloReal.answer(invocacao);
            leituras.countDown();
            if (!leituras.await(pausaMs, TimeUnit.MILLISECONDS)) {
                pausasEsgotadas.incrementAndGet();
            }
            return saldo;
        }).when(protocoloRepository).somarHorasAprovadasPorAluno(any(), any());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> chamadas = List.of(
                () -> aprovar(primeiro, coordenadorA), () -> aprovar(segundo, coordenadorB));
            List<Integer> status = new ArrayList<>();
            for (Future<Integer> resposta : executor.invokeAll(chamadas, 30, TimeUnit.SECONDS)) {
                status.add(resposta.get());
            }
            return status;
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * Roda a ação enquanto a aprovação segura o lock, depois de ler o saldo e antes de confirmar. A aprovação segue
     * assim que a ação termina ou, se a ação ficar esperando por ela, quando a pausa se esgota.
     */
    private DuranteAprovacao duranteAprovacao(Protocolo protocolo, long pausaMs, Callable<Integer> acao) throws Exception {
        CountDownLatch saldoLido = new CountDownLatch(1);
        CountDownLatch acaoTerminada = new CountDownLatch(1);
        AtomicBoolean terminouComLockPreso = new AtomicBoolean();
        Answer<?> protocoloReal = mockingDetails(protocoloRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocacao -> {
            Object saldo = protocoloReal.answer(invocacao);
            saldoLido.countDown();
            terminouComLockPreso.set(acaoTerminada.await(pausaMs, TimeUnit.MILLISECONDS));
            return saldo;
        }).when(protocoloRepository).somarHorasAprovadasPorAluno(any(), any());

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> aprovacao = executor.submit(() -> aprovar(protocolo, coordenadorA));
            assertThat(saldoLido.await(10, TimeUnit.SECONDS)).isTrue();
            int statusDaAcao = acao.call();
            acaoTerminada.countDown();
            return new DuranteAprovacao(aprovacao.get(30, TimeUnit.SECONDS), statusDaAcao, terminouComLockPreso.get());
        } finally {
            executor.shutdownNow();
        }
    }

    private int enviarCertificado(Usuario aluno, CategoriaAtividade categoria) throws Exception {
        MockMultipartFile arquivo = new MockMultipartFile(
            "arquivo", "certificado.pdf", MediaType.APPLICATION_PDF_VALUE, "conteudo".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile dados = new MockMultipartFile("dados", "", MediaType.APPLICATION_JSON_VALUE,
            objectMapper.writeValueAsBytes(new UploadCertificadoRequest(categoria.getId())));
        return mockMvc.perform(multipart("/api/aluno/certificados").file(arquivo).file(dados)
                .header("Authorization", "Bearer " + jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole())))
            .andReturn().getResponse().getStatus();
    }

    private int aprovar(Protocolo protocolo, Usuario coordenador) throws Exception {
        return decidir(protocolo, coordenador).getStatus();
    }

    private MockHttpServletResponse decidir(Protocolo protocolo, Usuario coordenador) throws Exception {
        return decidir(protocolo, coordenador, AcaoAuditoria.APROVAR, null);
    }

    private MockHttpServletResponse decidir(Protocolo protocolo, Usuario coordenador, AcaoAuditoria acao,
                                            String justificativa) throws Exception {
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(acao, null, null, justificativa);
        String token = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
        MockHttpServletResponse resposta = mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + token))
            .andReturn().getResponse();
        resposta.setCharacterEncoding(StandardCharsets.UTF_8.name());
        return resposta;
    }

    private BigDecimal horasAprovadasDoAluno(Usuario aluno) {
        return jdbcTemplate.queryForObject(
            "select coalesce(sum(carga_horaria_aproveitada), 0) from protocolo where aluno_id = ? and status = 'APROVADO'",
            BigDecimal.class, aluno.getId());
    }

    private BigDecimal horasAproveitadas(Protocolo protocolo) {
        return jdbcTemplate.queryForObject("select carga_horaria_aproveitada from protocolo where id = ?",
            BigDecimal.class, protocolo.getId());
    }

    private Curso salvarCurso(int cargaExigida) {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Saldo " + sufixo())
            .cargaHorariaComplementarExigida(cargaExigida)
            .build());
        cursos.add(curso.getId());
        return curso;
    }

    private CategoriaAtividade salvarCategoria(int teto) {
        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Saldo " + sufixo())
            .tetoHoras(teto)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .ativa(true)
            .build());
        categorias.add(categoria.getId());
        return categoria;
    }

    private Usuario salvarAluno(Curso curso) {
        String sufixo = sufixo();
        Usuario aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Saldo")
            .email("aluno.saldo." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_ALUNO)
            .matricula("SL" + sufixo)
            .curso(curso)
            .build());
        usuarios.add(aluno.getId());
        return aluno;
    }

    private Usuario salvarCoordenador() {
        Usuario coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Saldo")
            .email("coord.saldo." + sufixo() + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_COORDENADOR)
            .build());
        usuarios.add(coordenador.getId());
        return coordenador;
    }

    private Protocolo salvarProtocolo(Usuario aluno, CategoriaAtividade categoria, int carga) {
        Protocolo protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .cargaHorariaDeclarada(carga)
            .build());
        documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path("a-processar/saldo-" + protocolo.getId() + ".pdf")
            .nomeArquivoOriginal("certificado.pdf")
            .contentType("application/pdf")
            .tamanhoBytes(1024L)
            .hashSha256("hash-saldo-" + sufixo())
            .build());
        return protocolo;
    }

    private String sufixo() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record DuranteAprovacao(int statusDaAprovacao, int statusDaAcao, boolean terminouComLockPreso) {
    }
}
