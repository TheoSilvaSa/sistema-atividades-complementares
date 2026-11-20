package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.S3Service;
import jakarta.persistence.EntityManager;

/**
 * As datas são gravadas por SQL porque data_envio não é atualizável pela entidade e o @UpdateTimestamp
 * sobrescreveria data_atualizacao. O filtro pela categoria criada no teste isola os resultados.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class TriagemOrdenacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private S3Service s3Service;

    private Usuario aluno;
    private CategoriaAtividade categoria;
    private String tokenCoordenador;

    @BeforeEach
    void setUp() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);

        categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("Categoria Ordenação " + sufixo)
            .tetoHoras(100)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("50.00"))
            .ativa(true)
            .build());

        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Ordenação")
            .email("aluno.ordenacao." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_ALUNO)
            .matricula("OR" + sufixo)
            .build());

        Usuario coordenador = usuarioRepository.save(Usuario.builder()
            .nome("Coordenador Ordenação")
            .email("coord.ordenacao." + sufixo + "@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_COORDENADOR)
            .build());

        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
    }

    @Test
    void historico_deveTrazerADecisaoMaisRecentePrimeiro() throws Exception {
        List<Long> esperado = criarHistoricoComEnvioForaDaOrdemDaDecisao();

        assertThat(listarHistorico()).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"aluno.senhaHash,asc", "campoInexistente,desc", "dataEnvio,asc", "id,asc"})
    void historico_deveIgnorarOSortEnviadoPeloCliente(String sort) throws Exception {
        List<Long> esperado = criarHistoricoComEnvioForaDaOrdemDaDecisao();

        assertThat(listarHistorico("sort", sort)).isEqualTo(esperado);
    }

    @Test
    void historico_comDecisoesNoMesmoInstante_devePaginarPorIdDecrescenteSemRepetirNemPular() throws Exception {
        LocalDateTime mesmoInstante = dia(3, 10);
        Long primeiro = criarProtocolo(StatusProtocolo.APROVADO, dia(1, 1), mesmoInstante);
        Long segundo = criarProtocolo(StatusProtocolo.REJEITADO, dia(1, 2), mesmoInstante);
        Long terceiro = criarProtocolo(StatusProtocolo.APROVADO, dia(1, 3), mesmoInstante);

        List<Long> percorridos = new ArrayList<>();
        for (int pagina = 0; pagina < 3; pagina++) {
            percorridos.addAll(listarHistorico("size", "1", "page", String.valueOf(pagina)));
        }

        assertThat(percorridos).containsExactly(terceiro, segundo, primeiro);
    }

    @ParameterizedTest
    @EnumSource(value = StatusProtocolo.class, names = {"AGUARDANDO_AUDITORIA", "REVISAO_NECESSARIA"})
    void fila_deveManterQuemEnviouPrimeiroNoTopo(StatusProtocolo statusFila) throws Exception {
        List<Long> esperado = criarFilaComEnvioForaDaOrdemDoId(statusFila);

        assertThat(listar(statusFila.name())).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"aluno.senhaHash,asc", "campoInexistente,desc", "dataEnvio,desc", "id,desc"})
    void fila_deveIgnorarOSortEnviadoPeloCliente(String sort) throws Exception {
        List<Long> esperado = criarFilaComEnvioForaDaOrdemDoId(StatusProtocolo.AGUARDANDO_AUDITORIA);

        assertThat(listar(StatusProtocolo.AGUARDANDO_AUDITORIA.name(), "sort", sort)).isEqualTo(esperado);
    }

    /** O front-end depende disso para levar o usuário à última página com protocolos. */
    @Test
    void fila_comPaginaForaDoIntervalo_deveResponderListaVaziaComOTotalDePaginas() throws Exception {
        criarFilaComEnvioForaDaOrdemDoId(StatusProtocolo.AGUARDANDO_AUDITORIA);
        entityManager.flush();
        entityManager.clear();

        String corpo = mockMvc.perform(requisicao("size", "2", "page", "5")
                .param("status", StatusProtocolo.AGUARDANDO_AUDITORIA.name()))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        JsonNode pagina = objectMapper.readTree(corpo);
        assertThat(pagina.path("content").isArray()).isTrue();
        assertThat(pagina.path("content")).isEmpty();
        assertThat(pagina.path("number").asInt()).isEqualTo(5);
        assertThat(pagina.path("totalElements").asLong()).isEqualTo(3);
        assertThat(pagina.path("totalPages").asInt()).isEqualTo(2);
    }

    private List<Long> criarHistoricoComEnvioForaDaOrdemDaDecisao() {
        Long enviadoPrimeiro = criarProtocolo(StatusProtocolo.REJEITADO, dia(1, 1), dia(3, 10));
        Long enviadoPorUltimo = criarProtocolo(StatusProtocolo.APROVADO, dia(3, 1), dia(3, 5));
        Long decididoPorUltimo = criarProtocolo(StatusProtocolo.APROVADO, dia(2, 1), dia(3, 20));
        return List.of(decididoPorUltimo, enviadoPrimeiro, enviadoPorUltimo);
    }

    /** A ordem esperada difere das ordens por id e por data de atualização, nos dois sentidos. */
    private List<Long> criarFilaComEnvioForaDaOrdemDoId(StatusProtocolo statusFila) {
        Long enviadoPorUltimo = criarProtocolo(statusFila, dia(3, 3), dia(1, 3));
        Long enviadoPrimeiro = criarProtocolo(statusFila, dia(3, 1), dia(1, 1));
        Long enviadoNoMeio = criarProtocolo(statusFila, dia(3, 2), dia(1, 2));
        return List.of(enviadoPrimeiro, enviadoNoMeio, enviadoPorUltimo);
    }

    private Long criarProtocolo(StatusProtocolo statusProtocolo, LocalDateTime dataEnvio, LocalDateTime dataAtualizacao) {
        Protocolo protocolo = protocoloRepository.saveAndFlush(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(statusProtocolo)
            .cargaHorariaDeclarada(40)
            .build());
        jdbcTemplate.update("update protocolo set data_envio = ?, data_atualizacao = ? where id = ?",
            dataEnvio, dataAtualizacao, protocolo.getId());
        return protocolo.getId();
    }

    private LocalDateTime dia(int mes, int dia) {
        return LocalDateTime.of(2026, mes, dia, 12, 0);
    }

    private List<Long> listarHistorico(String... parametros) throws Exception {
        MockHttpServletRequestBuilder requisicao = requisicao(parametros)
            .param("status", StatusProtocolo.APROVADO.name())
            .param("status", StatusProtocolo.REJEITADO.name());
        return idsRetornados(requisicao);
    }

    private List<Long> listar(String statusFiltro, String... parametros) throws Exception {
        return idsRetornados(requisicao(parametros).param("status", statusFiltro));
    }

    private MockHttpServletRequestBuilder requisicao(String... parametros) {
        MockHttpServletRequestBuilder requisicao = get("/api/coordenacao/triagem")
            .param("categoriaId", categoria.getId().toString())
            .header("Authorization", "Bearer " + tokenCoordenador);
        for (int i = 0; i < parametros.length; i += 2) {
            requisicao.param(parametros[i], parametros[i + 1]);
        }
        return requisicao;
    }

    private List<Long> idsRetornados(MockHttpServletRequestBuilder requisicao) throws Exception {
        entityManager.flush();
        entityManager.clear();

        String corpo = mockMvc.perform(requisicao)
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        List<Long> ids = new ArrayList<>();
        for (JsonNode item : objectMapper.readTree(corpo).path("content")) {
            ids.add(item.path("protocoloId").asLong());
        }
        return ids;
    }
}
