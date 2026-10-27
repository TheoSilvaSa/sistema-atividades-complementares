package br.edu.tcc.atividades.controller;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.UsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class LoginEmailNormalizadoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        usuarioRepository.save(Usuario.builder()
            .nome("Aluno Normalizado")
            .email("aluno.normalizado@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_ALUNO)
            .matricula("NORM-001")
            .build());
    }

    @Test
    void login_comEmailEmMaiusculasEEspacosNasPontas_deveAutenticar() throws Exception {
        login("  Aluno.Normalizado@TESTE.com  ", "senha123")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void login_comEmailNormalizadoESenhaErrada_deveContinuarRetornando401() throws Exception {
        login(" ALUNO.NORMALIZADO@teste.com", "senha-errada")
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.detail").value("Credenciais inválidas."));
    }

    private ResultActions login(String email, String senha) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"email": "%s", "senha": "%s"}
                """.formatted(email, senha)));
    }
}
