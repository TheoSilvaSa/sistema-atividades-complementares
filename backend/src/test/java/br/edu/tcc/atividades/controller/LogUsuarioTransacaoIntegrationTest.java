package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;

import br.edu.tcc.atividades.domain.entity.LogUsuario;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.AcaoUsuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.LogUsuarioRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.LogUsuarioService;

/**
 * Sem @Transactional na classe: cada requisição confirma ou desfaz a própria transação, o que permite
 * verificar que a falha do log desfaz a ação. Os dados criados são removidos em @AfterEach.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
class LogUsuarioTransacaoIntegrationTest {

    private static final String SENHA_ALUNO = "senha123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private LogUsuarioService logUsuarioService;

    @MockitoBean
    private LogUsuarioRepository logUsuarioRepository;

    private Usuario aluno;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        aluno = salvarUsuario("Aluno Log", "aluno.log." + sufixo + "@teste.com", Role.ROLE_ALUNO, "LOG" + sufixo);
        coordenador = salvarUsuario("Coordenador Log", "coord.log." + sufixo + "@teste.com", Role.ROLE_COORDENADOR, null);
        when(logUsuarioRepository.save(any(LogUsuario.class))).thenThrow(new IllegalStateException("Falha simulada"));
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from usuario where id in (?, ?)", aluno.getId(), coordenador.getId());
    }

    @Test
    void alterarSenha_quandoGravacaoDoLogFalha_deveRetornar500EManterSenhaAnterior() throws Exception {
        String hashAnterior = hashAtual(aluno);

        mockMvc.perform(put("/api/usuarios/me/senha")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(aluno))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"senhaAtual": "%s", "novaSenha": "novaSenha1"}
                    """.formatted(SENHA_ALUNO)))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(hashAtual(aluno)).isEqualTo(hashAnterior);
        assertThat(passwordEncoder.matches(SENHA_ALUNO, hashAtual(aluno))).isTrue();
    }

    @Test
    void extratoPdfDaCoordenacao_quandoGravacaoDoLogFalha_naoDeveEntregarArquivo() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(header().doesNotExist(HttpHeaders.CONTENT_DISPOSITION));
    }

    @Test
    void extratoCsvDaCoordenacao_quandoGravacaoDoLogFalha_naoDeveEntregarArquivo() throws Exception {
        mockMvc.perform(get("/api/coordenacao/alunos/{id}/extrato/csv", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(header().doesNotExist(HttpHeaders.CONTENT_DISPOSITION));
    }

    @Test
    void cadastroDeAluno_quandoGravacaoDoLogFalha_deveRetornar500ENaoCriarOAluno() throws Exception {
        Long cursoId = jdbcTemplate.queryForObject(
            "insert into curso (nome, carga_horaria_complementar_exigida) values ('Curso Log', 200) returning id", Long.class);
        String email = "novo." + aluno.getMatricula().toLowerCase() + "@teste.com";
        try {
            mockMvc.perform(post("/api/coordenacao/alunos")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"nome": "Aluno Novo", "email": "%s", "matricula": "N%s", "cursoId": %d}
                        """.formatted(email, aluno.getMatricula(), cursoId)))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().string(not(containsString("senhaProvisoria"))));

            assertThat(usuarioRepository.findByEmail(email)).isEmpty();
        } finally {
            jdbcTemplate.update("delete from curso where id = ?", cursoId);
        }
    }

    @Test
    void redefinicaoDeSenha_quandoGravacaoDoLogFalha_deveRetornar500SemAlterarASenhaNemAFlag() throws Exception {
        String hashAnterior = hashAtual(aluno);

        mockMvc.perform(post("/api/coordenacao/alunos/{id}/redefinir-senha", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(content().string(not(containsString("senhaProvisoria"))));

        Usuario recarregado = usuarioRepository.findById(aluno.getId()).orElseThrow();
        assertThat(recarregado.getSenhaHash()).isEqualTo(hashAnterior);
        assertThat(recarregado.isDeveTrocarSenha()).isFalse();
        assertThat(passwordEncoder.matches(SENHA_ALUNO, recarregado.getSenhaHash())).isTrue();
    }

    @Test
    void inativacao_quandoGravacaoDoLogFalha_deveRetornar500EManterAContaAtiva() throws Exception {
        mockMvc.perform(post("/api/coordenacao/alunos/{id}/inativar", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isInternalServerError());

        Usuario recarregado = usuarioRepository.findById(aluno.getId()).orElseThrow();
        assertThat(recarregado.isAtivo()).isTrue();
        assertThat(recarregado.getSessoesInvalidadasEm()).isNull();
    }

    @Test
    void reativacao_quandoGravacaoDoLogFalha_deveRetornar500EManterAContaInativa() throws Exception {
        jdbcTemplate.update("update usuario set ativo = false where id = ?", aluno.getId());

        mockMvc.perform(post("/api/coordenacao/alunos/{id}/reativar", aluno.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(coordenador)))
            .andExpect(status().isInternalServerError());

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().isAtivo()).isFalse();
    }

    @Test
    void registrar_foraDeTransacao_deveSerRecusado() {
        assertThatThrownBy(() -> logUsuarioService.registrar(coordenador, aluno, AcaoUsuario.EXTRATO_PDF_BAIXADO, "10.0.0.1"))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    private String token(Usuario usuario) {
        return jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole());
    }

    private String hashAtual(Usuario usuario) {
        return usuarioRepository.findById(usuario.getId()).orElseThrow().getSenhaHash();
    }

    private Usuario salvarUsuario(String nome, String email, Role role, String matricula) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(email)
            .senhaHash(passwordEncoder.encode(SENHA_ALUNO))
            .role(role)
            .matricula(matricula)
            .build());
    }
}
