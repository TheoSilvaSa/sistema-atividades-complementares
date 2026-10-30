package br.edu.tcc.atividades.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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

/**
 * A V11 não pode bloquear ninguém: usuários sem a coluna preenchida (os anteriores à migração ou um INSERT manual)
 * ficam ativos e continuam entrando.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class MigracaoV11IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void colunaAtivo_deveSerNotNullComPadraoTrue() {
        Map<String, Object> coluna = jdbcTemplate.queryForMap("""
            select is_nullable, column_default from information_schema.columns
            where table_name = 'usuario' and column_name = 'ativo'
            """);

        assertThat(coluna.get("is_nullable")).isEqualTo("NO");
        assertThat(coluna.get("column_default")).isEqualTo("true");
    }

    @Test
    void usuarioInseridoSemAColuna_deveFicarAtivo() {
        Long id = inserirUsuarioLegado("legado.v11@teste.com");

        assertThat(jdbcTemplate.queryForObject("select ativo from usuario where id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    void usuarioCriadoPeloBuilder_deveNascerAtivo() {
        assertThat(Usuario.builder().email("builder@teste.com").role(Role.ROLE_ALUNO).build().isAtivo()).isTrue();
        assertThat(new Usuario().isAtivo()).isTrue();
    }

    @Test
    void usuarioLegado_deveLogarEAcessarNormalmente() throws Exception {
        inserirUsuarioLegado("legado.v11@teste.com");

        String resposta = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email": "legado.v11@teste.com", "senha": "senha123"}
                    """))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(resposta).get("accessToken").asText();

        mockMvc.perform(get("/api/coordenacao/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk());
    }

    @Test
    void checkDoLogUsuario_deveAceitarAsAcoesDeContaERecusarAcaoDesconhecida() {
        Long id = inserirUsuarioLegado("legado.v11@teste.com");

        for (String acao : new String[] {"CONTA_INATIVADA", "CONTA_REATIVADA", "SENHA_REDEFINIDA"}) {
            jdbcTemplate.update("insert into log_usuario (autor_id, usuario_alvo_id, acao, ip_origem) values (?, ?, ?, ?)",
                id, id, acao, "127.0.0.1");
        }
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into log_usuario (autor_id, usuario_alvo_id, acao, ip_origem) values (?, ?, ?, ?)",
                id, id, "ACAO_INEXISTENTE", "127.0.0.1"))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Long inserirUsuarioLegado(String email) {
        return jdbcTemplate.queryForObject(
            "insert into usuario (nome, email, senha_hash, role) values (?, ?, ?, ?) returning id",
            Long.class, "Usuário Legado", email, passwordEncoder.encode("senha123"), "ROLE_COORDENADOR");
    }
}
