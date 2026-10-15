package br.edu.tcc.atividades.controller;

import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class CoordenacaoDashboardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private Clock clock;

    @Test
    void dashboard_deveRetornarCartoesESeriesDosGraficos() throws Exception {
        Usuario coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Painel")
            .email("painel.coordenador@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_COORDENADOR)
            .build());
        String token = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
        YearMonth mesAtual = YearMonth.now(clock);

        mockMvc.perform(get("/api/coordenacao/dashboard").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalPendentes").isNumber())
            .andExpect(jsonPath("$.totalEmAnalise").isNumber())
            .andExpect(jsonPath("$.totalAprovados").isNumber())
            .andExpect(jsonPath("$.totalRejeitados").isNumber())
            .andExpect(jsonPath("$.totalAlunosAptos").isNumber())
            .andExpect(jsonPath("$.totalAlunosPendentes").isNumber())
            .andExpect(jsonPath("$.totalDiretoAuditoria").isNumber())
            .andExpect(jsonPath("$.alunosPorFaixa.length()").value(6))
            .andExpect(jsonPath("$.alunosPorFaixa[0].faixa").value("DE_0_A_25"))
            .andExpect(jsonPath("$.alunosPorFaixa[5].faixa").value("SEM_CARGA_DEFINIDA"))
            .andExpect(jsonPath("$.revisoesPorMotivo.length()").value(4))
            .andExpect(jsonPath("$.revisoesPorMotivo[0].motivo").value("BAIXA_CONFIANCA_OCR"))
            .andExpect(jsonPath("$.enviosPorMes.length()").value(12))
            .andExpect(jsonPath("$.enviosPorMes[11].ano").value(mesAtual.getYear()))
            .andExpect(jsonPath("$.enviosPorMes[11].mes").value(mesAtual.getMonthValue()))
            .andExpect(jsonPath("$.categoriasMaisUsadas.length()").value(lessThanOrEqualTo(10)));
    }
}
