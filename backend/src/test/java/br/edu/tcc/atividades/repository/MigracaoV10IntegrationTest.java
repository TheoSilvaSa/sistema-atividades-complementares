package br.edu.tcc.atividades.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import jakarta.persistence.EntityManager;

/**
 * A V10 não pode deslogar ninguém: usuários sem a coluna preenchida (os anteriores à migração ou um INSERT manual)
 * ficam com sessoes_invalidadas_em nula e continuam entrando. O contexto subir já prova o ddl-auto: validate.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class MigracaoV10IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void colunaSessoesInvalidadasEm_deveSerNulavelComFusoESemPadrao() {
        Map<String, Object> coluna = jdbcTemplate.queryForMap("""
            select is_nullable, data_type, column_default from information_schema.columns
            where table_name = 'usuario' and column_name = 'sessoes_invalidadas_em'
            """);

        assertThat(coluna.get("is_nullable")).isEqualTo("YES");
        assertThat(coluna.get("data_type")).isEqualTo("timestamp with time zone");
        assertThat(coluna.get("column_default")).isNull();
    }

    @Test
    void usuarioInseridoSemAColuna_deveFicarComSessoesInvalidadasEmNula() {
        Long id = inserirUsuarioLegado("legado.v10@teste.com");

        assertThat(jdbcTemplate.queryForObject("select sessoes_invalidadas_em from usuario where id = ?",
            Instant.class, id)).isNull();
    }

    @Test
    void usuarioLegado_deveLogarEAcessarNormalmente() throws Exception {
        inserirUsuarioLegado("legado.v10@teste.com");

        String resposta = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email": "legado.v10@teste.com", "senha": "senha123"}
                    """))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(resposta).get("accessToken").asText();

        mockMvc.perform(get("/api/coordenacao/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk());
    }

    @Test
    void instanteGravado_deveSerOMesmoNoBancoENaLeituraSemDeslocamentoDeFuso() {
        Instant instante = Instant.parse("2026-03-10T15:30:45.123456Z");
        Usuario usuario = usuarioRepository.saveAndFlush(Usuario.builder()
            .nome("Usuário Fuso")
            .email("fuso.v10@teste.com")
            .senhaHash(passwordEncoder.encode("senha123"))
            .role(Role.ROLE_ALUNO)
            .sessoesInvalidadasEm(instante)
            .build());
        entityManager.clear();

        BigDecimal epoch = jdbcTemplate.queryForObject(
            "select extract(epoch from sessoes_invalidadas_em) from usuario where id = ?", BigDecimal.class,
            usuario.getId());
        assertThat(epoch).isEqualByComparingTo("1773156645.123456");
        assertThat(usuarioRepository.findById(usuario.getId()).orElseThrow().getSessoesInvalidadasEm())
            .isEqualTo(instante);
    }

    private Long inserirUsuarioLegado(String email) {
        return jdbcTemplate.queryForObject(
            "insert into usuario (nome, email, senha_hash, role) values (?, ?, ?, ?) returning id",
            Long.class, "Usuário Legado", email, passwordEncoder.encode("senha123"), "ROLE_COORDENADOR");
    }
}
