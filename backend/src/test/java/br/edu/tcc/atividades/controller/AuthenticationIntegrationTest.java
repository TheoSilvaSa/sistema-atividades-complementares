package br.edu.tcc.atividades.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.request.LoginRequest;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class AuthenticationIntegrationTest {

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
    private String jwtSecret;

    private Usuario aluno;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Teste Auth")
            .cargaHorariaComplementarExigida(200)
            .build());

        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Auth")
            .email("aluno.auth@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_ALUNO)
            .matricula("2024001")
            .curso(curso)
            .build());

        coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Auth")
            .email("coordenador.auth@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_COORDENADOR)
            .build());
    }

    @Test
    void login_deveRetornarTokenParaCredenciaisValidas() throws Exception {
        LoginRequest request = new LoginRequest(aluno.getEmail(), "senha123");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    void login_deveRetornar401ParaCredenciaisInvalidas() throws Exception {
        LoginRequest request = new LoginRequest(aluno.getEmail(), "senha-errada");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value("Credenciais inválidas."));
    }

    @Test
    void login_deveRetornar400ParaEmailInvalido() throws Exception {
        LoginRequest request = new LoginRequest("nao-e-um-email", "senha123");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest());
    }

    @Test
    void endpointProtegido_semToken_deveRetornar401ComProblemDetail() throws Exception {
        esperarNaoAutenticado(mockMvc.perform(get("/api/aluno/certificados")), "/api/aluno/certificados");
    }

    @Test
    void endpointProtegido_comCabecalhoQueNaoEBearer_deveRetornar401() throws Exception {
        esperarNaoAutenticado(mockMvc.perform(get("/api/aluno/certificados")
                .header(HttpHeaders.AUTHORIZATION, "Basic dXN1YXJpbzpzZW5oYQ==")), "/api/aluno/certificados");
    }

    @Test
    void endpointProtegido_comTokenMalformado_deveRetornar401() throws Exception {
        esperarNaoAutenticado(mockMvc.perform(get("/api/aluno/certificados")
                .header(HttpHeaders.AUTHORIZATION, "Bearer abc.def.ghi")), "/api/aluno/certificados");
    }

    @Test
    void endpointProtegido_comTokenAssinadoComOutraChave_deveRetornar401() throws Exception {
        JwtTokenProvider outroEmissor = new JwtTokenProvider("outra-chave-secreta-com-pelo-menos-32-caracteres", 60_000);
        String token = outroEmissor.gerarToken(aluno.getEmail(), aluno.getRole());

        esperarNaoAutenticado(mockMvc.perform(get("/api/aluno/certificados")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), "/api/aluno/certificados");
    }

    @Test
    void endpointProtegido_comTokenExpirado_deveRetornar401() throws Exception {
        JwtTokenProvider emissorExpirado = new JwtTokenProvider(jwtSecret, -60_000);
        String token = emissorExpirado.gerarToken(coordenador.getEmail(), coordenador.getRole());

        esperarNaoAutenticado(mockMvc.perform(get("/api/coordenacao/dashboard")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), "/api/coordenacao/dashboard");
    }

    @Test
    void endpointProtegido_semToken_deveRetornar401ComCabecalhosCors() throws Exception {
        mockMvc.perform(get("/api/aluno/certificados")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
    }

    @Test
    void endpointDeAluno_comTokenDeCoordenador_deveRetornar403ComProblemDetail() throws Exception {
        String token = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());

        esperarAcessoNegado(mockMvc.perform(get("/api/aluno/certificados")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), "/api/aluno/certificados");
    }

    @Test
    void endpointDeCoordenacao_comTokenDeAluno_deveRetornar403ComProblemDetail() throws Exception {
        String token = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());

        esperarAcessoNegado(mockMvc.perform(get("/api/coordenacao/dashboard")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), "/api/coordenacao/dashboard");
    }

    private void esperarNaoAutenticado(ResultActions resultado, String instance) throws Exception {
        resultado
            .andExpect(status().isUnauthorized())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.title").value("Unauthorized"))
            .andExpect(jsonPath("$.detail").value("Autenticação necessária. Faça login novamente."))
            .andExpect(jsonPath("$.instance").value(instance))
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    private void esperarAcessoNegado(ResultActions resultado, String instance) throws Exception {
        resultado
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.title").value("Forbidden"))
            .andExpect(jsonPath("$.detail").value("Acesso negado para este recurso."))
            .andExpect(jsonPath("$.instance").value(instance))
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }
}
