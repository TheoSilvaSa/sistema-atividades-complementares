package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Documento;
import br.edu.tcc.atividades.domain.entity.Notificacao;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.domain.enums.TipoNotificacao;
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
@ExtendWith(OutputCaptureExtension.class)
class RedefinicaoSenhaIntegrationTest {

    private static final String URL = "/api/coordenacao/alunos/{alunoId}/redefinir-senha";
    private static final String SENHA_ANTIGA = "senha123";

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

    @Value("${app.jwt.secret}")
    private String segredo;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Usuario aluno;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder().nome("Curso Redefinição").cargaHorariaComplementarExigida(200).build());
        aluno = salvarUsuario("Aluno Redefinição", "aluno.redefinicao@teste.com", Role.ROLE_ALUNO, "REDEF-001", curso);
        coordenador = salvarUsuario("Coordenador Redefinição", "coord.redefinicao@teste.com", Role.ROLE_COORDENADOR, null, null);
    }

    @Test
    void redefinir_deveRetornar200ComSenhaProvisoriaENoStore() throws Exception {
        redefinir(coordenador, aluno.getId())
            .andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
            .andExpect(jsonPath("$.id").value(aluno.getId()))
            .andExpect(jsonPath("$.nome").value("Aluno Redefinição"))
            .andExpect(jsonPath("$.email").value("aluno.redefinicao@teste.com"))
            .andExpect(jsonPath("$.matricula").value("REDEF-001"))
            .andExpect(jsonPath("$.senhaProvisoria").isString());
    }

    @Test
    void redefinir_deveGravarHashNovoLigarAFlagERegistrarLog() throws Exception {
        String hashAnterior = hashAtual();

        String senha = redefinirComSucesso().get("senhaProvisoria").asText();

        Usuario recarregado = usuarioRepository.findById(aluno.getId()).orElseThrow();
        assertThat(recarregado.getSenhaHash()).isNotEqualTo(hashAnterior).isNotEqualTo(senha).startsWith("$2");
        assertThat(passwordEncoder.matches(senha, recarregado.getSenhaHash())).isTrue();
        assertThat(recarregado.isDeveTrocarSenha()).isTrue();
        assertThat(senha).hasSize(12).matches("^[A-Za-z0-9]+$").matches(".*[A-Za-z].*").matches(".*\\d.*")
            .doesNotContain("0", "O", "o", "1", "l", "I");

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .singleElement()
            .satisfies(log -> {
                assertThat(log.getAutor().getId()).isEqualTo(coordenador.getId());
                assertThat(log.getUsuarioAlvo().getId()).isEqualTo(aluno.getId());
                assertThat(log.getAcao()).isEqualTo(AcaoUsuario.SENHA_REDEFINIDA);
                assertThat(log.getIpOrigem()).isEqualTo("203.0.113.7");
                assertThat(log.getDetalhe()).isNull();
            });
    }

    @Test
    void redefinir_senhaAntigaDeveDeixarDeFuncionarEANovaDeveExigirATroca() throws Exception {
        String senha = redefinirComSucesso().get("senhaProvisoria").asText();

        login(SENHA_ANTIGA).andExpect(status().isUnauthorized());
        login(senha).andExpect(status().isOk()).andExpect(jsonPath("$.trocaSenhaObrigatoria").value(true));
    }

    @Test
    void redefinir_naoDeveAlterarOsDadosDoAluno() throws Exception {
        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Redefinição")
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());
        Protocolo protocolo = protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(StatusProtocolo.APROVADO)
            .cargaHorariaDeclarada(40)
            .cargaHorariaAproveitada(new BigDecimal("20"))
            .avaliadoPor(coordenador)
            .build());
        documentoRepository.save(Documento.builder()
            .protocolo(protocolo)
            .path("processados/2026/1/simulado.pdf")
            .nomeArquivoOriginal("certificado.pdf")
            .contentType("application/pdf")
            .tamanhoBytes(1024L)
            .hashSha256("hash-redefinicao-" + protocolo.getId())
            .build());
        notificacaoRepository.save(Notificacao.builder()
            .usuario(aluno)
            .protocolo(protocolo)
            .tipo(TipoNotificacao.APROVADO)
            .titulo("Certificado aprovado")
            .mensagem("Mensagem")
            .build());
        entityManager.flush();
        List<String> antes = dadosDoAluno();

        redefinirComSucesso();
        entityManager.flush();

        assertThat(dadosDoAluno()).isEqualTo(antes).hasSize(4);
    }

    @Test
    void redefinir_naoDeveGravarSenhaNemHashNoLogNemEscreverASenhaNoConsole(CapturedOutput saida) throws Exception {
        String senha = redefinirComSucesso().get("senhaProvisoria").asText();
        entityManager.flush();
        String hash = hashAtual();

        List<String> linhas = jdbcTemplate.queryForList(
            "select row_to_json(l)::text from log_usuario l where usuario_alvo_id = ?", String.class, aluno.getId());
        assertThat(linhas).singleElement().asString().doesNotContain(senha, hash, "$2a$", "$2b$");
        assertThat(saida.getAll()).doesNotContain(senha);
    }

    @Test
    void redefinir_comTokenDeAluno_deveRetornar403SemAlterarASenha() throws Exception {
        String hashAnterior = hashAtual();

        redefinir(aluno, aluno.getId()).andExpect(status().isForbidden());

        assertThat(hashAtual()).isEqualTo(hashAnterior);
    }

    @Test
    void redefinir_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(post(URL, aluno.getId())).andExpect(status().isUnauthorized());
    }

    @Test
    void redefinir_comIdInexistente_deveRetornar404() throws Exception {
        redefinir(coordenador, Long.MAX_VALUE)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Aluno não encontrado: id=" + Long.MAX_VALUE));
    }

    @Test
    void redefinir_comIdDeCoordenador_deveRetornar404ComAMesmaMensagemSemAlterarASenha() throws Exception {
        Usuario outroCoordenador = salvarUsuario("Outro Coordenador", "outro.coord.redefinicao@teste.com",
            Role.ROLE_COORDENADOR, null, null);
        String hashAnterior = outroCoordenador.getSenhaHash();

        redefinir(coordenador, outroCoordenador.getId())
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.detail").value("Aluno não encontrado: id=" + outroCoordenador.getId()));

        Usuario recarregado = usuarioRepository.findById(outroCoordenador.getId()).orElseThrow();
        assertThat(recarregado.getSenhaHash()).isEqualTo(hashAnterior);
        assertThat(recarregado.isDeveTrocarSenha()).isFalse();
        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(outroCoordenador.getId())).isEmpty();
    }

    @Test
    void redefinir_comSessaoDoAlunoAberta_deveRecusarOTokenAntigoComSessaoExpirada() throws Exception {
        String tokenAluno = TokenDeTeste.emitidoHa(Duration.ofSeconds(5), segredo, aluno.getEmail(), aluno.getRole());

        redefinirComSucesso();

        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("SESSAO_EXPIRADA"));
        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().getSessoesInvalidadasEm()).isNotNull();
    }

    private List<String> dadosDoAluno() {
        Long id = aluno.getId();
        return List.of(
            jdbcTemplate.queryForObject("select row_to_json(u)::text from (select id, nome, email, role, matricula, "
                + "curso_id, criado_em from usuario where id = ?) u", String.class, id),
            jdbcTemplate.queryForObject("select json_agg(p order by p.id)::text from protocolo p where aluno_id = ?",
                String.class, id),
            jdbcTemplate.queryForObject("select json_agg(d order by d.id)::text from documento d "
                + "join protocolo p on p.id = d.protocolo_id where p.aluno_id = ?", String.class, id),
            jdbcTemplate.queryForObject("select json_agg(n order by n.id)::text from notificacao n where usuario_id = ?",
                String.class, id));
    }

    private JsonNode redefinirComSucesso() throws Exception {
        String corpo = redefinir(coordenador, aluno.getId())
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(corpo);
    }

    private ResultActions redefinir(Usuario autor, Long alunoId) throws Exception {
        return mockMvc.perform(post(URL, alunoId)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.gerarToken(autor.getEmail(), autor.getRole()))
            .header("X-Forwarded-For", "203.0.113.7, 10.0.0.1"));
    }

    private ResultActions login(String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"email": "aluno.redefinicao@teste.com", "senha": "%s"}
                """.formatted(senha)));
    }

    private String hashAtual() {
        return jdbcTemplate.queryForObject("select senha_hash from usuario where id = ?", String.class, aluno.getId());
    }

    private Usuario salvarUsuario(String nome, String email, Role role, String matricula, Curso curso) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(email)
            .senhaHash(passwordEncoder.encode(SENHA_ANTIGA))
            .role(role)
            .matricula(matricula)
            .curso(curso)
            .build());
    }
}
