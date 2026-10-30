package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class CadastroAlunoIntegrationTest {

    private static final String URL = "/api/coordenacao/alunos";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private LogUsuarioRepository logUsuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Curso curso;
    private Usuario coordenador;
    private Usuario alunoExistente;

    @BeforeEach
    void setUp() {
        curso = cursoRepository.save(Curso.builder().nome("Curso Cadastro").cargaHorariaComplementarExigida(200).build());
        coordenador = salvarUsuario("Coordenador Cadastro", "coord.cadastro@teste.com", Role.ROLE_COORDENADOR, null);
        alunoExistente = salvarUsuario("Aluno Existente", "existente.cadastro@teste.com", Role.ROLE_ALUNO, "EXIST-001");
    }

    @Test
    void cadastrar_deveRetornar201ComSenhaProvisoriaENoStore() throws Exception {
        cadastrar(coordenador, corpo(" Maria Souza ", " Maria.Cadastro@Teste.COM ", " 2026.001 ", curso.getId()))
            .andExpect(status().isCreated())
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.nome").value("Maria Souza"))
            .andExpect(jsonPath("$.email").value("maria.cadastro@teste.com"))
            .andExpect(jsonPath("$.matricula").value("2026.001"))
            .andExpect(jsonPath("$.cursoId").value(curso.getId()))
            .andExpect(jsonPath("$.cursoNome").value("Curso Cadastro"))
            .andExpect(jsonPath("$.senhaProvisoria").isString());
    }

    @Test
    void cadastrar_deveGravarHashRoleAlunoECursoERegistrarLog() throws Exception {
        JsonNode resposta = cadastrarComSucesso("maria.cadastro@teste.com", "2026.001");

        Usuario aluno = usuarioRepository.findById(resposta.get("id").asLong()).orElseThrow();
        String senha = resposta.get("senhaProvisoria").asText();
        assertThat(aluno.getRole()).isEqualTo(Role.ROLE_ALUNO);
        assertThat(aluno.getCurso().getId()).isEqualTo(curso.getId());
        assertThat(aluno.getSenhaHash()).isNotEqualTo(senha).startsWith("$2");
        assertThat(passwordEncoder.matches(senha, aluno.getSenhaHash())).isTrue();

        assertThat(logUsuarioRepository.findByUsuarioAlvoIdOrderByTimestampDesc(aluno.getId()))
            .singleElement()
            .satisfies(log -> {
                assertThat(log.getAutor().getId()).isEqualTo(coordenador.getId());
                assertThat(log.getUsuarioAlvo().getId()).isEqualTo(aluno.getId());
                assertThat(log.getAcao()).isEqualTo(AcaoUsuario.ALUNO_CADASTRADO);
                assertThat(log.getIpOrigem()).isEqualTo("203.0.113.7");
                assertThat(log.getDetalhe()).isNull();
            });
    }

    @Test
    void cadastrar_deveGravarOAlunoObrigadoATrocarASenhaProvisoria() throws Exception {
        long id = cadastrarComSucesso("maria.cadastro@teste.com", "2026.001").get("id").asLong();

        assertThat(jdbcTemplate.queryForObject("select deve_trocar_senha from usuario where id = ?", Boolean.class, id))
            .isTrue();
    }

    @Test
    void cadastrar_deveCriarOAlunoAtivo() throws Exception {
        long id = cadastrarComSucesso("maria.cadastro@teste.com", "2026.001").get("id").asLong();

        assertThat(jdbcTemplate.queryForObject("select ativo from usuario where id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    void cadastrar_senhaGeradaDeveRespeitarAsRegras() throws Exception {
        String senha = cadastrarComSucesso("maria.cadastro@teste.com", "2026.001").get("senhaProvisoria").asText();

        assertThat(senha).hasSize(12).matches("^[A-Za-z0-9]+$").matches(".*[A-Za-z].*").matches(".*\\d.*")
            .doesNotContain("0", "O", "o", "1", "l", "I");
    }

    @Test
    void cadastrar_alunoCriadoDeveAutenticarComASenhaDevolvida() throws Exception {
        String senha = cadastrarComSucesso("maria.cadastro@teste.com", "2026.001").get("senhaProvisoria").asText();

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email": "maria.cadastro@teste.com", "senha": "%s"}
                    """.formatted(senha)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void cadastrar_naoDeveGravarSenhaNemHashNoLogNemEscreverASenhaNoConsole(CapturedOutput saida) throws Exception {
        JsonNode resposta = cadastrarComSucesso("maria.cadastro@teste.com", "2026.001");
        String senha = resposta.get("senhaProvisoria").asText();
        String hash = usuarioRepository.findById(resposta.get("id").asLong()).orElseThrow().getSenhaHash();

        List<String> linhas = jdbcTemplate.queryForList(
            "select row_to_json(l)::text from log_usuario l where usuario_alvo_id = ?", String.class, resposta.get("id").asLong());
        assertThat(linhas).singleElement().asString().doesNotContain(senha, hash, "$2a$", "$2b$");
        assertThat(saida.getAll()).doesNotContain(senha);
    }

    @Test
    void cadastrar_comRoleNoCorpo_deveIgnorarECriarComoAluno() throws Exception {
        MvcResult resultado = cadastrar(coordenador, """
                {"nome": "Maria", "email": "maria.cadastro@teste.com", "matricula": "2026001",
                 "cursoId": %d, "role": "ROLE_COORDENADOR"}
                """.formatted(curso.getId()))
            .andExpect(status().isCreated())
            .andReturn();

        long id = objectMapper.readTree(resultado.getResponse().getContentAsString()).get("id").asLong();
        assertThat(usuarioRepository.findById(id).orElseThrow().getRole()).isEqualTo(Role.ROLE_ALUNO);
    }

    @Test
    void cadastrar_comEmailJaCadastradoEmOutraCaixaEComEspacos_deveRetornar422NoCampoEmail() throws Exception {
        cadastrar(coordenador, corpo("Outro", "  EXISTENTE.Cadastro@teste.com ", "2026002", curso.getId()))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("Já existe um usuário cadastrado com este e-mail."))
            .andExpect(jsonPath("$.errors.email").value("Já existe um usuário cadastrado com este e-mail."));

        assertThat(contarUsuariosComMatricula("2026002")).isZero();
    }

    @Test
    void cadastrar_comEmailLegadoGravadoComMaiusculas_deveRetornar422() throws Exception {
        salvarUsuario("Legado", "Legado.Cadastro@Teste.com", Role.ROLE_ALUNO, "LEG-001");

        cadastrar(coordenador, corpo("Outro", "legado.cadastro@teste.com", "2026002", curso.getId()))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void cadastrar_comMatriculaJaCadastradaEmOutraCaixa_deveRetornar422NoCampoMatricula() throws Exception {
        cadastrar(coordenador, corpo("Outro", "outro.cadastro@teste.com", " exist-001 ", curso.getId()))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.errors.matricula").value("Já existe um usuário cadastrado com esta matrícula."));

        assertThat(usuarioRepository.findByEmail("outro.cadastro@teste.com")).isEmpty();
    }

    @Test
    void cadastrar_comCursoInexistente_deveRetornar422NoCampoCursoId() throws Exception {
        cadastrar(coordenador, corpo("Outro", "outro.cadastro@teste.com", "2026002", Long.MAX_VALUE))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.errors.cursoId").value("Curso não encontrado."));

        assertThat(usuarioRepository.findByEmail("outro.cadastro@teste.com")).isEmpty();
    }

    @Test
    void cadastrar_comCamposInvalidos_deveRetornar400ComOsCampos() throws Exception {
        cadastrar(coordenador, """
                {"nome": " ", "email": "sem-arroba", "matricula": "2026 001"}
                """)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.nome").exists())
            .andExpect(jsonPath("$.errors.email").value("E-mail inválido"))
            .andExpect(jsonPath("$.errors.matricula").exists())
            .andExpect(jsonPath("$.errors.cursoId").value("Curso é obrigatório"));
    }

    @Test
    void cadastrar_comCamposAcimaDoTamanho_deveRetornar400() throws Exception {
        cadastrar(coordenador, corpo("a".repeat(151), "a".repeat(64) + "@" + "b".repeat(60) + "." + "c".repeat(60),
                "1".repeat(31), curso.getId()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.nome").value("Nome deve ter no máximo 150 caracteres"))
            .andExpect(jsonPath("$.errors.email").value("E-mail deve ter no máximo 180 caracteres"))
            .andExpect(jsonPath("$.errors.matricula").value("Matrícula deve ter no máximo 30 caracteres"));
    }

    @Test
    void cadastrar_comTokenDeAluno_deveRetornar403() throws Exception {
        cadastrar(alunoExistente, corpo("Outro", "outro.cadastro@teste.com", "2026002", curso.getId()))
            .andExpect(status().isForbidden());

        assertThat(usuarioRepository.findByEmail("outro.cadastro@teste.com")).isEmpty();
    }

    @Test
    void cadastrar_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Outro", "outro.cadastro@teste.com", "2026002", curso.getId())))
            .andExpect(status().isUnauthorized());

        assertThat(usuarioRepository.findByEmail("outro.cadastro@teste.com")).isEmpty();
    }

    private JsonNode cadastrarComSucesso(String email, String matricula) throws Exception {
        MvcResult resultado = cadastrar(coordenador, corpo("Maria Souza", email, matricula, curso.getId()))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(resultado.getResponse().getContentAsString());
    }

    private ResultActions cadastrar(Usuario autor, String corpo) throws Exception {
        return mockMvc.perform(post(URL)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.gerarToken(autor.getEmail(), autor.getRole()))
            .header("X-Forwarded-For", "203.0.113.7, 10.0.0.1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(corpo));
    }

    private String corpo(String nome, String email, String matricula, Long cursoId) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
            "nome", nome, "email", email, "matricula", matricula, "cursoId", cursoId));
    }

    private Integer contarUsuariosComMatricula(String matricula) {
        return jdbcTemplate.queryForObject("select count(*) from usuario where matricula = ?", Integer.class, matricula);
    }

    private Usuario salvarUsuario(String nome, String email, Role role, String matricula) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(email)
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(role)
            .matricula(matricula)
            .build());
    }
}
