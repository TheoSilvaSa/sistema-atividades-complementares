package br.edu.tcc.atividades.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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
            .andExpect(status().isUnauthorized());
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
    void endpointProtegido_semToken_deveSerNegado() throws Exception {
        mockMvc.perform(get("/api/aluno/certificados"))
            .andExpect(status().is4xxClientError());
    }

    @Test
    void endpointDeAluno_comTokenDeCoordenador_deveRetornar403() throws Exception {
        String token = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());

        mockMvc.perform(get("/api/aluno/certificados")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isForbidden());
    }

    @Test
    void endpointDeCoordenacao_comTokenDeAluno_deveRetornar403() throws Exception {
        String token = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());

        mockMvc.perform(get("/api/coordenacao/dashboard")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isForbidden());
    }
}
