package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.oneOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.security.TokenDeTeste;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class TrocaSenhaObrigatoriaIntegrationTest {

    private static final String SENHA = "senha123";
    private static final String CODIGO = "TROCA_SENHA_OBRIGATORIA";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Value("${app.jwt.secret}")
    private String segredo;

    private Usuario aluno;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder().nome("Curso Troca").cargaHorariaComplementarExigida(200).build());
        aluno = salvarUsuario("Aluno Troca", "aluno.troca@teste.com", Role.ROLE_ALUNO, "TROCA-001", curso);
        coordenador = salvarUsuario("Coordenador Troca", "coord.troca@teste.com", Role.ROLE_COORDENADOR, null, null);
    }

    static Stream<Arguments> rotasDoAluno() {
        return Stream.of(
            Arguments.of(HttpMethod.GET, "/api/aluno/dashboard"),
            Arguments.of(HttpMethod.GET, "/api/aluno/categorias"),
            Arguments.of(HttpMethod.GET, "/api/aluno/certificados"),
            Arguments.of(HttpMethod.GET, "/api/aluno/certificados/1/documento"),
            Arguments.of(HttpMethod.GET, "/api/aluno/extrato"),
            Arguments.of(HttpMethod.GET, "/api/aluno/extrato/csv"),
            Arguments.of(HttpMethod.GET, "/api/aluno/notificacoes"),
            Arguments.of(HttpMethod.GET, "/api/aluno/notificacoes/nao-lidas/contagem"),
            Arguments.of(HttpMethod.PATCH, "/api/aluno/notificacoes/lidas"));
    }

    static Stream<Arguments> rotasDaCoordenacao() {
        return Stream.of(
            Arguments.of(HttpMethod.GET, "/api/coordenacao/dashboard"),
            Arguments.of(HttpMethod.GET, "/api/coordenacao/triagem"),
            Arguments.of(HttpMethod.GET, "/api/coordenacao/alunos"),
            Arguments.of(HttpMethod.GET, "/api/coordenacao/alunos/1/extrato"),
            Arguments.of(HttpMethod.GET, "/api/coordenacao/categorias"),
            Arguments.of(HttpMethod.GET, "/api/coordenacao/cursos"),
            Arguments.of(HttpMethod.POST, "/api/coordenacao/alunos"));
    }

    /** Rotas que não casam com nenhum prefixo e caem na regra final do SecurityConfig. */
    static Stream<String> rotasForaDosPrefixos() {
        return Stream.of("/api/rota-inexistente", "/actuator/health", "/qualquer-coisa", "/error");
    }

    @Test
    void login_comFlagLigada_deveInformarATrocaObrigatoria() throws Exception {
        ligarFlag(aluno);

        login(aluno.getEmail()).andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.trocaSenhaObrigatoria").value(true));
    }

    @Test
    void login_comFlagDesligada_deveInformarQueATrocaNaoEObrigatoria() throws Exception {
        login(aluno.getEmail()).andExpect(status().isOk())
            .andExpect(jsonPath("$.trocaSenhaObrigatoria").value(false));
    }

    @ParameterizedTest
    @MethodSource("rotasDoAluno")
    void alunoComFlagLigada_deveReceber403ComCodigoNasRotasDoAluno(HttpMethod metodo, String rota) throws Exception {
        ligarFlag(aluno);

        mockMvc.perform(comToken(request(metodo, rota), aluno))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value(CODIGO))
            .andExpect(jsonPath("$.detail").value("Troque a senha provisória para continuar."));
    }

    @Test
    void alunoComFlagLigada_naoDeveEnviarCertificado() throws Exception {
        ligarFlag(aluno);

        mockMvc.perform(comToken(multipart("/api/aluno/certificados"), aluno))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value(CODIGO));
    }

    @ParameterizedTest
    @MethodSource("rotasDaCoordenacao")
    void coordenadorComFlagLigada_deveReceber403ComCodigoNasRotasDaCoordenacao(HttpMethod metodo, String rota)
            throws Exception {
        ligarFlag(coordenador);

        mockMvc.perform(comToken(request(metodo, rota), coordenador))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value(CODIGO));
    }

    @ParameterizedTest
    @MethodSource("rotasForaDosPrefixos")
    void usuarioComFlagLigada_deveReceber403ComCodigoNasRotasQueCaemNaRegraFinal(String rota) throws Exception {
        ligarFlag(aluno);

        mockMvc.perform(comToken(get(rota), aluno))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value(CODIGO));
    }

    @ParameterizedTest
    @MethodSource("rotasForaDosPrefixos")
    void usuarioSemFlag_naRegraFinal_naoDeveSerBarradoPelaSeguranca(String rota) throws Exception {
        mockMvc.perform(comToken(get(rota), aluno))
            .andExpect(status().is(not(oneOf(401, 403))));
    }

    @ParameterizedTest
    @MethodSource("rotasForaDosPrefixos")
    void semToken_naRegraFinal_deveContinuarCom401(String rota) throws Exception {
        mockMvc.perform(get(rota)).andExpect(status().isUnauthorized());
    }

    @Test
    void usuarioComFlagLigada_naoDeveUsarOutroMetodoNaRotaDeSenha() throws Exception {
        ligarFlag(aluno);

        mockMvc.perform(comToken(post("/api/usuarios/me/senha"), aluno))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value(CODIGO));
    }

    @Test
    void usuarioComFlagLigada_deveTrocarASenhaEAcessarComOTokenNovo() throws Exception {
        ligarFlag(aluno);
        String tokenAntigo = TokenDeTeste.emitidoHa(Duration.ofSeconds(5), segredo, aluno.getEmail(), aluno.getRole());

        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isForbidden());

        String resposta = mockMvc.perform(put("/api/usuarios/me/senha")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoSenha(SENHA, "novaSenha1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.trocaSenhaObrigatoria").value(false))
            .andReturn().getResponse().getContentAsString();
        String tokenNovo = objectMapper.readTree(resposta).get("accessToken").asText();

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().isDeveTrocarSenha()).isFalse();
        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenNovo))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAntigo))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.codigo").value("SESSAO_EXPIRADA"));
        login(aluno.getEmail(), "novaSenha1").andExpect(jsonPath("$.trocaSenhaObrigatoria").value(false));
    }

    @Test
    void coordenadorComFlagLigada_deveConseguirTrocarASenha() throws Exception {
        ligarFlag(coordenador);

        mockMvc.perform(comToken(put("/api/usuarios/me/senha"), coordenador)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoSenha(SENHA, "novaSenha1")))
            .andExpect(status().isOk());

        mockMvc.perform(comToken(get("/api/coordenacao/dashboard"), coordenador)).andExpect(status().isOk());
    }

    @Test
    void usuarioComFlagLigada_deveReceberAsMensagensDeValidacaoDaTroca() throws Exception {
        ligarFlag(aluno);

        mockMvc.perform(comToken(put("/api/usuarios/me/senha"), aluno)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoSenha(SENHA, "curta1")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors.novaSenha").value("Nova senha deve ter entre 8 e 72 caracteres"));

        mockMvc.perform(comToken(put("/api/usuarios/me/senha"), aluno)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoSenha("errada123", "novaSenha1")))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail").value("Senha atual incorreta."));

        mockMvc.perform(comToken(put("/api/usuarios/me/senha"), aluno)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpoSenha(SENHA, SENHA)))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.detail").value("A nova senha deve ser diferente da atual."));

        assertThat(usuarioRepository.findById(aluno.getId()).orElseThrow().isDeveTrocarSenha()).isTrue();
    }

    @Test
    void flagLigadaComSessaoAberta_deveBloquearOTokenJaEmitido() throws Exception {
        String token = token(aluno);
        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk());

        ligarFlag(aluno);

        mockMvc.perform(get("/api/aluno/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value(CODIGO));
    }

    @Test
    void roleTrocadaSemFlag_deveManterO403SemCodigo() throws Exception {
        mockMvc.perform(comToken(get("/api/coordenacao/dashboard"), aluno))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.detail").value("Acesso negado para este recurso."))
            .andExpect(jsonPath("$.codigo").doesNotExist());
    }

    @Test
    void tokenDeEmailSemCadastro_deveRetornar401GenericoSemCodigo() throws Exception {
        String token = jwtTokenProvider.gerarToken("sem.cadastro@teste.com", Role.ROLE_COORDENADOR);

        mockMvc.perform(get("/api/coordenacao/categorias").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("Autenticação necessária. Faça login novamente."))
            .andExpect(jsonPath("$.codigo").doesNotExist());
    }

    private ResultActions login(String email) throws Exception {
        return login(email, SENHA);
    }

    private ResultActions login(String email, String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("email", email, "senha", senha))));
    }

    private MockHttpServletRequestBuilder comToken(MockHttpServletRequestBuilder requisicao, Usuario usuario) {
        return requisicao.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(usuario));
    }

    private String token(Usuario usuario) {
        return jwtTokenProvider.gerarToken(usuario.getEmail(), usuario.getRole());
    }

    private String corpoSenha(String senhaAtual, String novaSenha) {
        return """
            {"senhaAtual": "%s", "novaSenha": "%s"}
            """.formatted(senhaAtual, novaSenha);
    }

    private void ligarFlag(Usuario usuario) {
        usuario.setDeveTrocarSenha(true);
        usuarioRepository.saveAndFlush(usuario);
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
