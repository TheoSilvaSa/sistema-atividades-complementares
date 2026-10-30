package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
import br.edu.tcc.atividades.dto.request.DecisaoAuditoriaRequest;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.DocumentoRepository;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;
import br.edu.tcc.atividades.repository.NotificacaoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.security.TokenDeTeste;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class ContaAlunoIntegrationTest {

    private static final String URL_INATIVAR = "/api/coordenacao/alunos/{alunoId}/inativar";
    private static final String URL_REATIVAR = "/api/coordenacao/alunos/{alunoId}/reativar";
    private static final String SENHA = "senha123";
    private static final String MENSAGEM_CONTA_INATIVA = "Sua conta foi desativada. Procure a coordenação.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private DocumentoRepository documentoRepository;

    @Autowired
    private NotificacaoRepository notificacaoRepository;

    @Autowired
    private LogUsuarioRepository logUsuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Value("${app.jwt.secret}")
    private String segredo;

    private Usuario aluno;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder().nome("Curso Conta").cargaHorariaComplementarExigida(200).build());
        aluno = salvarUsuario("Aluno Conta", "aluno.conta@teste.com", Role.ROLE_ALUNO, "CONTA-001", curso);
        coordenador = salvarUsuario("Coordenador Conta", "coord.conta@teste.com", Role.ROLE_COORDENADOR, null, null);
    }

    @Test
    void inativar_deveRetornar200ComOEstadoRegistrarLogEInvalidarAsSessoes() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(aluno.getId()))
            .andExpect(jsonPath("$.nome").value("Aluno Conta"))
            .andExpect(jsonPath("$.email").value("aluno.conta@teste.com"))
            .andExpect(jsonPath("$.matricula").value("CONTA-001"))
            .andExpect(jsonPath("$.ativo").value(false));

        Usuario recarregado = usuarioRepository.findById(aluno.getId()).orElseThrow();
        assertThat(recarregado.isAtivo()).isFalse();
        assertThat(recarregado.getSessoesInvalidadasEm()).isNotNull();
        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .singleElement()
            .satisfies(log -> {
                assertThat(log.getAutor().getId()).isEqualTo(coordenador.getId());
                assertThat(log.getAcao()).isEqualTo(AcaoUsuario.CONTA_INATIVADA);
                assertThat(log.getIpOrigem()).isEqualTo("203.0.113.7");
                assertThat(log.getDetalhe()).isNull();
            });
    }

    @Test
    void inativar_contaJaInativa_deveSerIdempotenteSemLogDuplicado() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        acao(URL_INATIVAR, coordenador, aluno.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ativo").value(false));

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId())).hasSize(1);
    }

    @Test
    void reativar_contaAtiva_deveSerIdempotenteSemLog() throws Exception {
        acao(URL_REATIVAR, coordenador, aluno.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ativo").value(true));

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId())).isEmpty();
    }

    @Test
    void reativar_deveDevolverOAcessoComAMesmaSenhaSemReviverOTokenAntigo() throws Exception {
        String tokenAntigo = TokenDeTeste.emitidoHa(Duration.ofSeconds(5), segredo, aluno.getEmail(), aluno.getRole());
        String hashAnterior = hashAtual();
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        acao(URL_REATIVAR, coordenador, aluno.getId())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ativo").value(true));

        assertThat(hashAtual()).isEqualTo(hashAnterior);
        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .extracting(log -> log.getAcao())
            .containsExactlyInAnyOrder(AcaoUsuario.CONTA_INATIVADA, AcaoUsuario.CONTA_REATIVADA);
        String tokenNovo = objectMapper.readTree(login(aluno.getEmail(), SENHA)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString())
            .get("accessToken").asText();
        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenNovo))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("SESSAO_EXPIRADA"));
    }

    @Test
    void inativar_comSessaoDoAlunoAberta_deveRecusarAProximaRequisicaoComContaInativa() throws Exception {
        String token = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());
        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk());

        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CONTA_INATIVA"))
            .andExpect(jsonPath("$.detail").value(MENSAGEM_CONTA_INATIVA));
    }

    @Test
    void contaInativa_devePrevalecerSobreTrocaPendenteESessaoInvalidada() throws Exception {
        String tokenAntigo = TokenDeTeste.emitidoHa(Duration.ofSeconds(5), segredo, aluno.getEmail(), aluno.getRole());
        jdbcTemplate.update("update usuario set deve_trocar_senha = true where id = ?", aluno.getId());
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CONTA_INATIVA"));
        mockMvc.perform(put("/api/usuarios/me/senha").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CONTA_INATIVA"));
    }

    @Test
    void login_deContaInativaComASenhaCorreta_deveRetornar401ComContaInativa() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        login(aluno.getEmail(), SENHA)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("CONTA_INATIVA"))
            .andExpect(jsonPath("$.detail").value(MENSAGEM_CONTA_INATIVA))
            .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    void login_deContaInativaComSenhaErrada_deveResponderIgualAUmEmailInexistente() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        for (ResultActions resultado : List.of(login(aluno.getEmail(), "errada123"),
                login("ninguem.conta@teste.com", "errada123"))) {
            resultado
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas."))
                .andExpect(jsonPath("$.codigo").doesNotExist());
        }
    }

    @Test
    void inativar_naoDeveAlterarOsDadosDoAluno() throws Exception {
        Protocolo protocolo = criarProtocolo(StatusProtocolo.APROVADO);
        notificacaoRepository.save(Notificacao.builder()
            .usuario(aluno)
            .protocolo(protocolo)
            .tipo(TipoNotificacao.APROVADO)
            .titulo("Certificado aprovado")
            .mensagem("Mensagem")
            .build());
        entityManager.flush();
        String hashAnterior = hashAtual();
        List<String> antes = dadosDoAluno();

        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());
        acao(URL_REATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        assertThat(dadosDoAluno()).isEqualTo(antes).hasSize(4);
        assertThat(hashAtual()).isEqualTo(hashAnterior);
    }

    @Test
    void protocolosDoAlunoInativo_devemContinuarNaTriagemEAuditaveis() throws Exception {
        Protocolo protocolo = criarProtocolo(StatusProtocolo.AGUARDANDO_AUDITORIA);
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        mockMvc.perform(get("/api/coordenacao/triagem")
                .param("categoriaId", protocolo.getCategoria().getId().toString())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].protocoloId").value(protocolo.getId()));
        mockMvc.perform(post("/api/coordenacao/protocolos/{id}/decisao", protocolo.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                    new DecisaoAuditoriaRequest(AcaoAuditoria.REJEITAR, null, null, "Documento ilegível"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REJEITADO"));
    }

    @Test
    void extratosDoAlunoInativo_devemContinuarBaixaveisPelaCoordenacao() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isOk());
    }

    @Test
    void listagem_deveInformarSeAContaEstaAtiva() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        mockMvc.perform(get("/api/coordenacao/alunos").param("termoBusca", "CONTA-001")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(aluno.getId()))
            .andExpect(jsonPath("$.content[0].ativo").value(false));
    }

    @Test
    void cadastro_comEmailOuMatriculaDeAlunoInativo_deveContinuarOcupado() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());

        mockMvc.perform(post("/api/coordenacao/alunos")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nome": "Outro", "email": "aluno.conta@teste.com", "matricula": "CONTA-002", "cursoId": %d}
                    """.formatted(aluno.getCurso().getId())))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void redefinirSenha_deAlunoInativo_deveRetornar422SemAlterarASenha() throws Exception {
        acao(URL_INATIVAR, coordenador, aluno.getId()).andExpect(status().isOk());
        String hashAnterior = hashAtual();

        acao("/api/coordenacao/alunos/{alunoId}/redefinir-senha", coordenador, aluno.getId())
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail").value("Conta inativa. Reative a conta antes de redefinir a senha."));

        assertThat(hashAtual()).isEqualTo(hashAnterior);
        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId())).hasSize(1);
    }

    @Test
    void inativar_comTokenDeAluno_deveRetornar403SemAlterarAConta() throws Exception {
        acao(URL_INATIVAR, aluno, aluno.getId()).andExpect(status().isForbidden());
        acao(URL_REATIVAR, aluno, aluno.getId()).andExpect(status().isForbidden());

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().isAtivo()).isTrue();
    }

    @Test
    void inativar_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(post(URL_INATIVAR, aluno.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(post(URL_REATIVAR, aluno.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    void inativar_comIdInexistente_deveRetornar404() throws Exception {
        acao(URL_INATIVAR, coordenador, Long.MAX_VALUE)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Aluno não encontrado: id=" + Long.MAX_VALUE));
        acao(URL_REATIVAR, coordenador, Long.MAX_VALUE).andExpect(status().isNotFound());
    }

    @Test
    void inativar_comIdDeCoordenador_deveRetornar404SemInativarNemRegistrarLog() throws Exception {
        Usuario outroCoordenador = salvarUsuario("Outro Coordenador", "outro.coord.conta@teste.com",
            Role.ROLE_COORDENADOR, null, null);

        acao(URL_INATIVAR, coordenador, outroCoordenador.getId())
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Aluno não encontrado: id=" + outroCoordenador.getId()));
        acao(URL_INATIVAR, coordenador, coordenador.getId()).andExpect(status().isNotFound());

        assertThat(usuarioRepository.findById(outroCoordenador.getId()).orElseThrow().isAtivo()).isTrue();
        assertThat(usuarioRepository.findById(coordenador.getId()).orElseThrow().isAtivo()).isTrue();
        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(outroCoordenador.getId())).isEmpty();
        mockMvc.perform(get("/api/coordenacao/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isOk());
    }

    private Protocolo criarProtocolo(StatusProtocolo status) {
        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Conta")
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());
        Protocolo protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(status)
            .cargaHorariaDeclarada(40)
            .cargaHorariaAproveitada(status == StatusProtocolo.APROVADO ? new BigDecimal("20") : null)
            .avaliadoPor(status == StatusProtocolo.APROVADO ? coordenador : null)
            .build());
        documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path("a-processar/conta-" + protocolo.getId() + ".pdf")
            .nomeArquivoOriginal("certificado.pdf")
            .contentType("application/pdf")
            .tamanhoBytes(1024L)
            .hashSha256("hash-conta-" + protocolo.getId())
            .build());
        return protocolo;
    }

    /** Dados do aluno fora das colunas de acesso (ativo e sessoes_invalidadas_em mudam de propósito). */
    private List<String> dadosDoAluno() {
        Long id = aluno.getId();
        return List.of(
            jdbcTemplate.queryForObject("select row_to_json(u)::text from (select id, nome, email, role, matricula, "
                + "curso_id, deve_trocar_senha, criado_em from usuario where id = ?) u", String.class, id),
            jdbcTemplate.queryForObject("select json_agg(p order by p.id)::text from protocolo p where aluno_id = ?",
                String.class, id),
            jdbcTemplate.queryForObject("select json_agg(d order by d.id)::text from documento d "
                + "join protocolo p on p.id = d.protocolo_id where p.aluno_id = ?", String.class, id),
            jdbcTemplate.queryForObject("select json_agg(n order by n.id)::text from notificacao n where usuario_id = ?",
                String.class, id));
    }

    private ResultActions acao(String url, Usuario autor, Long alunoId) throws Exception {
        return mockMvc.perform(post(url, alunoId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(autor))
            .header("X-Forwarded-For", "203.0.113.7, 10.0.0.1"));
    }

    private ResultActions login(String email, String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"email": "%s", "senha": "%s"}
                """.formatted(email, senha)));
    }

    private String token(Usuario usuario) {
        return jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole());
    }

    private String hashAtual() {
        return jdbcTemplate.queryForObject("select senha_hash from usuario where id = ?", String.class, aluno.getId());
    }

    private Usuario salvarUsuario(String nome, String email, Role role, String matricula, Curso curso) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(email)
            .senhaHash(passwordEncoder.encode(SENHA))
            .role(role)
            .matricula(matricula)
            .curso(curso)
            .build());
    }
}
