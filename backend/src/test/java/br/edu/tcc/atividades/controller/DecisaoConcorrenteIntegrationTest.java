package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.LogAuditoria;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.LogAuditoriaRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.S3Service;

/**
 * Sem @Transactional na classe: as decisões precisam de transações reais e concorrentes, e o
 * arquivamento só roda depois de um commit de verdade. A barreira fica em findByEmail, chamado em
 * decidir() depois da checagem de status e antes de qualquer escrita, então as duas requisições
 * sempre passam pela checagem antes de uma delas gravar. O filtro JWT não usa esse método.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class DecisaoConcorrenteIntegrationTest {

    private static final String MENSAGEM_CONCORRENCIA =
        "Este certificado acabou de ser decidido por outro coordenador. Recarregue a página.";
    private static final String MENSAGEM_JA_FINALIZADO = "Protocolo já finalizado não permite novas decisões.";
    private static final String PATH_A_PROCESSAR = "a-processar/concorrente.pdf";
    private static final String PATH_PROCESSADO = "processados/concorrente.pdf";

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
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private DocumentoRepository documentoRepository;

    @Autowired
    private LogAuditoriaRepository logAuditoriaRepository;

    @Autowired
    private NotificacaoRepository notificacaoRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoSpyBean
    private UsuarioRepository usuarioRepository;

    @MockitoBean
    private S3Service s3Service;

    private Curso curso;
    private CategoriaAtividade categoria;
    private CategoriaAtividade outraCategoria;
    private Usuario aluno;
    private Usuario coordenadorA;
    private Usuario coordenadorB;
    private Protocolo protocolo;

    @BeforeEach
    void setUp() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);

        curso = cursoRepository.save(Curso.builder()
            .nome("Curso Concorrência " + sufixo)
            .cargaHorariaComplementarExigida(200)
            .build());

        categoria = salvarCategoria("Categoria Concorrência " + sufixo);
        outraCategoria = salvarCategoria("Outra Categoria Concorrência " + sufixo);

        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Concorrência")
            .email("aluno.concorrencia." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_ALUNO)
            .matricula("CC" + sufixo)
            .curso(curso)
            .build());

        coordenadorA = salvarCoordenador("coord.a." + sufixo + "@teste.com");
        coordenadorB = salvarCoordenador("coord.b." + sufixo + "@teste.com");

        protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.AGUARDANDO_AUDITORIA)
            .cargaHorariaDeclarada(40)
            .build());

        documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path(PATH_A_PROCESSAR)
            .nomeArquivoOriginal("certificado.pdf")
            .contentType("application/pdf")
            .tamanhoBytes(1024L)
            .hashSha256("hash-concorrencia-" + sufixo)
            .build());

        when(s3Service.extrairExtensao(any())).thenReturn("pdf");
        when(s3Service.copiarParaProcessados(any(), any(), any(), any(), any())).thenReturn(PATH_PROCESSADO);
    }

    @AfterEach
    void limparDados() {
        jdbcTemplate.update("delete from notificacao where protocolo_id = ?", protocolo.getId());
        jdbcTemplate.update("delete from log_auditoria where protocolo_id = ?", protocolo.getId());
        jdbcTemplate.update("delete from documento where protocolo_id = ?", protocolo.getId());
        jdbcTemplate.update("delete from protocolo where id = ?", protocolo.getId());
        jdbcTemplate.update("delete from usuario where id in (?, ?, ?)", aluno.getId(), coordenadorA.getId(), coordenadorB.getId());
        jdbcTemplate.update("delete from categoria_atividade where id in (?, ?)", categoria.getId(), outraCategoria.getId());
        jdbcTemplate.update("delete from curso where id = ?", curso.getId());
    }

    @ParameterizedTest(name = "{0} x {1}")
    @CsvSource({"APROVAR,APROVAR", "APROVAR,REJEITAR", "REJEITAR,REJEITAR"})
    void decisoesConcorrentes_soUmaDeveGravar(AcaoAuditoria primeira, AcaoAuditoria segunda) throws Exception {
        List<Resposta> respostas = decidirAoMesmoTempo(
            new Decisao(coordenadorA, primeira, null), new Decisao(coordenadorB, segunda, null));

        Resposta vencedora = unicaComStatus(respostas, 200);
        assertRecusadaPorConcorrencia(unicaComStatus(respostas, 409));

        AcaoAuditoria acaoVencedora = vencedora.decisao().acao();
        assertThat(protocoloRepository.findById(protocolo.getId()).orElseThrow().getStatus())
            .isEqualTo(acaoVencedora == AcaoAuditoria.APROVAR ? StatusProtocolo.APROVADO : StatusProtocolo.REJEITADO);
        assertThat(avaliadorGravado()).isEqualTo(vencedora.decisao().coordenador().getId());
        assertThat(versaoGravada()).isEqualTo(1L);

        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).extracting(Notificacao::getTipo)
            .containsExactly(acaoVencedora == AcaoAuditoria.APROVAR ? TipoNotificacao.APROVADO : TipoNotificacao.REJEITADO);
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId()))
            .extracting(LogAuditoria::getAcaoRealizada).containsExactly(acaoVencedora);
        assertArquivadoUmaVez();
    }

    @Test
    void decisoesConcorrentes_comCategoriaAlterada_soUmaDeveGravar() throws Exception {
        List<Resposta> respostas = decidirAoMesmoTempo(
            new Decisao(coordenadorA, AcaoAuditoria.APROVAR, outraCategoria.getId()),
            new Decisao(coordenadorB, AcaoAuditoria.APROVAR, null));

        Resposta vencedora = unicaComStatus(respostas, 200);
        assertRecusadaPorConcorrencia(unicaComStatus(respostas, 409));

        Long categoriaEsperada = vencedora.decisao().categoriaId() != null ? outraCategoria.getId() : categoria.getId();
        assertThat(jdbcTemplate.queryForObject("select categoria_id from protocolo where id = ?", Long.class, protocolo.getId()))
            .isEqualTo(categoriaEsperada);
        assertThat(versaoGravada()).isEqualTo(1L);
        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).hasSize(1);
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId())).hasSize(1);
        assertArquivadoUmaVez();
    }

    @Test
    void cancelarConcorrenteComAprovar_naoDeveImpedirADecisao() throws Exception {
        List<Resposta> respostas = decidirAoMesmoTempo(
            new Decisao(coordenadorA, AcaoAuditoria.CANCELAR, null), new Decisao(coordenadorB, AcaoAuditoria.APROVAR, null));

        assertThat(respostas).extracting(Resposta::status).containsExactly(200, 200);
        assertThat(protocoloRepository.findById(protocolo.getId()).orElseThrow().getStatus()).isEqualTo(StatusProtocolo.APROVADO);
        assertThat(versaoGravada()).isEqualTo(1L);
        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).extracting(Notificacao::getTipo)
            .containsExactly(TipoNotificacao.APROVADO);
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId()))
            .extracting(LogAuditoria::getAcaoRealizada)
            .containsExactlyInAnyOrder(AcaoAuditoria.CANCELAR, AcaoAuditoria.APROVAR);
        assertArquivadoUmaVez();
    }

    @Test
    void cancelar_naoDeveIncrementarAVersao() throws Exception {
        Resposta resposta = enviar(new Decisao(coordenadorA, AcaoAuditoria.CANCELAR, null));

        assertThat(resposta.status()).isEqualTo(200);
        assertThat(versaoGravada()).isZero();
        verify(s3Service, never()).copiarParaProcessados(any(), any(), any(), any(), any());
    }

    @Test
    void decisoesSequenciais_devemManterO422() throws Exception {
        assertThat(enviar(new Decisao(coordenadorA, AcaoAuditoria.APROVAR, null)).status()).isEqualTo(200);

        Resposta segunda = enviar(new Decisao(coordenadorB, AcaoAuditoria.REJEITAR, null));

        assertThat(segunda.status()).isEqualTo(422);
        assertThat(segunda.corpo().path("detail").asText()).isEqualTo(MENSAGEM_JA_FINALIZADO);
        assertThat(segunda.corpo().path("codigo").asText()).isEqualTo("PROTOCOLO_JA_FINALIZADO");
        assertThat(protocoloRepository.findById(protocolo.getId()).orElseThrow().getStatus()).isEqualTo(StatusProtocolo.APROVADO);
        assertThat(versaoGravada()).isEqualTo(1L);
        assertThat(notificacaoRepository.findByProtocoloId(protocolo.getId())).hasSize(1);
        assertThat(logAuditoriaRepository.findByProtocoloIdOrderByTimestampDesc(protocolo.getId())).hasSize(1);
        assertArquivadoUmaVez();
    }

    @Test
    void arquivamento_naoDeveAlterarADataDaDecisaoNemAVersao() throws Exception {
        Timestamp antesDaDecisao = Timestamp.valueOf("2026-01-01 12:00:00");
        jdbcTemplate.update("update protocolo set data_atualizacao = ? where id = ?", antesDaDecisao, protocolo.getId());
        AtomicReference<Timestamp> gravadaNaDecisao = new AtomicReference<>();
        when(s3Service.copiarParaProcessados(any(), any(), any(), any(), any())).thenAnswer(invocacao -> {
            gravadaNaDecisao.set(dataAtualizacaoGravada());
            return PATH_PROCESSADO;
        });

        assertThat(enviar(new Decisao(coordenadorA, AcaoAuditoria.APROVAR, null)).status()).isEqualTo(200);

        assertThat(gravadaNaDecisao.get()).isAfter(antesDaDecisao);
        assertThat(documentoRepository.findByProtocoloId(protocolo.getId())).get()
            .extracting(Documento::getPath).isEqualTo(PATH_PROCESSADO);
        assertThat(dataAtualizacaoGravada()).isEqualTo(gravadaNaDecisao.get());
        assertThat(versaoGravada()).isEqualTo(1L);
        assertArquivadoUmaVez();
    }

    private Timestamp dataAtualizacaoGravada() {
        return jdbcTemplate.queryForObject("select data_atualizacao from protocolo where id = ?", Timestamp.class, protocolo.getId());
    }

    private List<Resposta> decidirAoMesmoTempo(Decisao primeira, Decisao segunda) throws Exception {
        CyclicBarrier barreira = new CyclicBarrier(2);
        Answer<?> repositorioReal = mockingDetails(usuarioRepository).getMockCreationSettings().getDefaultAnswer();
        doAnswer(invocacao -> {
            barreira.await(10, TimeUnit.SECONDS);
            return repositorioReal.answer(invocacao);
        }).when(usuarioRepository).findByEmail(any());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Resposta>> chamadas = List.of(() -> enviar(primeira), () -> enviar(segunda));
            List<Resposta> respostas = new ArrayList<>();
            for (Future<Resposta> resposta : executor.invokeAll(chamadas, 30, TimeUnit.SECONDS)) {
                respostas.add(resposta.get());
            }
            return respostas;
        } finally {
            executor.shutdownNow();
        }
    }

    private Resposta enviar(Decisao decisao) throws Exception {
        String justificativa = decisao.acao() == AcaoAuditoria.REJEITAR ? "Documento ilegível" : null;
        DecisaoAuditoriaRequest request = new DecisaoAuditoriaRequest(decisao.acao(), decisao.categoriaId(), null, justificativa);
        String token = jwtTokenProvider.gerarToken(decisao.coordenador().getEmail(), decisao.coordenador().getRole());

        MockHttpServletResponse resposta = mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + token))
            .andReturn().getResponse();

        return new Resposta(decisao, resposta.getStatus(), objectMapper.readTree(resposta.getContentAsString(StandardCharsets.UTF_8)));
    }

    private Resposta unicaComStatus(List<Resposta> respostas, int status) {
        assertThat(respostas).extracting(Resposta::status).containsExactlyInAnyOrder(200, 409);
        return respostas.stream().filter(resposta -> resposta.status() == status).findFirst().orElseThrow();
    }

    private void assertRecusadaPorConcorrencia(Resposta resposta) {
        assertThat(resposta.corpo().path("codigo").asText()).isEqualTo("DECISAO_CONCORRENTE");
        assertThat(resposta.corpo().path("detail").asText()).isEqualTo(MENSAGEM_CONCORRENCIA);
    }

    private void assertArquivadoUmaVez() {
        verify(s3Service, times(1)).copiarParaProcessados(any(), any(), any(), any(), any());
        verify(s3Service, times(1)).excluir(PATH_A_PROCESSAR);
    }

    private Long versaoGravada() {
        return jdbcTemplate.queryForObject("select versao from protocolo where id = ?", Long.class, protocolo.getId());
    }

    private Long avaliadorGravado() {
        return jdbcTemplate.queryForObject("select avaliado_por_id from protocolo where id = ?", Long.class, protocolo.getId());
    }

    private CategoriaAtividade salvarCategoria(String nome) {
        return categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome(nome)
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());
    }

    private Usuario salvarCoordenador(String email) {
        return usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Concorrência")
            .email(email)
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_COORDENADOR)
            .build());
    }

    private record Decisao(Usuario coordenador, AcaoAuditoria acao, Long categoriaId) {
    }

    private record Resposta(Decisao decisao, int status, JsonNode corpo) {
    }
}
