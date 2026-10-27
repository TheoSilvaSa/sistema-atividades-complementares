package br.edu.tcc.atividades.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

/**
 * Simula o cadastro concorrente: a verificação prévia não encontra o duplicado (como se o outro envio ainda
 * não tivesse sido confirmado), e a recusa vem da constraint do banco.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class CadastroAlunoConcorrenciaIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private Curso curso;
    private Usuario coordenador;

    @BeforeEach
    void setUp() {
        curso = cursoRepository.save(Curso.builder().nome("Curso Concorrência").cargaHorariaComplementarExigida(200).build());
        coordenador = salvarUsuario("Coordenador Concorrência", "coord.concorrencia@teste.com", Role.ROLE_COORDENADOR, null);
        salvarUsuario("Aluno Concorrência", "aluno.concorrencia@teste.com", Role.ROLE_ALUNO, "CONC-001");
        doReturn(false).when(usuarioRepository).existsByEmailIgnoreCase(anyString());
        doReturn(false).when(usuarioRepository).existsByMatriculaIgnoreCase(anyString());
    }

    @Test
    void cadastrar_quandoAConstraintDeEmailRecusa_deveRetornar422NoCampoEmail() throws Exception {
        cadastrar("aluno.concorrencia@teste.com", "CONC-002")
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.errors.email").value("Já existe um usuário cadastrado com este e-mail."));
    }

    @Test
    void cadastrar_quandoAConstraintDeMatriculaRecusa_deveRetornar422NoCampoMatricula() throws Exception {
        cadastrar("novo.concorrencia@teste.com", "CONC-001")
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.errors.matricula").value("Já existe um usuário cadastrado com esta matrícula."));
    }

    private ResultActions cadastrar(String email, String matricula) throws Exception {
        return mockMvc.perform(post("/api/coordenacao/alunos")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole()))
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"nome": "Aluno Novo", "email": "%s", "matricula": "%s", "cursoId": %d}
                """.formatted(email, matricula, curso.getId())));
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
