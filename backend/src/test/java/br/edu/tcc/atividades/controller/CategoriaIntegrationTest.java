package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class CategoriaIntegrationTest {

    private static final String URL = "/api/coordenacao/categorias";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private String tokenCoordenador;

    @BeforeEach
    void setUp() {
        Usuario coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Categorias")
            .email("categorias.coordenador@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_COORDENADOR)
            .build());
        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
    }

    @Test
    void criar_deveAceitarCategoriaSemLimite() throws Exception {
        mockMvc.perform(post(URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Categoria Sem Limite Teste", "null")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.nome").value("Categoria Sem Limite Teste"))
            .andExpect(jsonPath("$.tetoHoras").value((Object) null));

        CategoriaAtividade salva = categoriaAtividadeRepository.findAll().stream()
            .filter(categoria -> categoria.getNome().equals("Categoria Sem Limite Teste"))
            .findFirst()
            .orElseThrow();
        assertThat(salva.getTetoHoras()).isNull();
    }

    @Test
    void criar_deveManterCategoriaComTeto() throws Exception {
        mockMvc.perform(post(URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Categoria Com Teto Teste", "30")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.tetoHoras").value(30));
    }

    @Test
    void criar_deveRejeitarTetoZero() throws Exception {
        mockMvc.perform(post(URL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Categoria Teto Zero Teste", "0")))
            .andExpect(status().isBadRequest());
    }

    @Test
    void atualizar_devePermitirAlternarEntreSemLimiteETeto() throws Exception {
        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Edicao Teste")
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.HORAS_FIXAS)
            .horasFixasPorComprovante(new BigDecimal("2"))
            .ativa(true)
            .build());

        mockMvc.perform(put(URL + "/" + categoria.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Categoria Edicao Teste", "null")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tetoHoras").value((Object) null));

        mockMvc.perform(put(URL + "/" + categoria.getId())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador)
                .contentType(MediaType.APPLICATION_JSON)
                .content(corpo("Categoria Edicao Teste", "40")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tetoHoras").value(40));
    }

    private String corpo(String nome, String tetoHoras) {
        return """
            {
              "nome": "%s",
              "tetoHoras": %s,
              "eixoAcademico": "ENSINO",
              "modoCalculo": "HORAS_FIXAS",
              "percentualAproveitamento": null,
              "horasFixasPorComprovante": 2,
              "horasMinimasComprovante": 2,
              "horasMaximasComprovante": 4
            }
            """.formatted(nome, tetoHoras);
    }
}
