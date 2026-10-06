package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.AlunoResumoResponse;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import br.edu.tcc.atividades.service.AlunoListagemService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "test"})
@Transactional
class AlunoListagemIntegrationTest {

    private static final String URL = "/api/coordenacao/alunos";
    private static final String PREFIXO = "RF13Lst";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private AlunoListagemService alunoListagemService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Usuario alunoApto;
    private Usuario alunoPendente;
    private Usuario alunoSemCurso;
    private String tokenCoordenador;
    private String tokenAluno;

    @BeforeEach
    void setUp() {
        Curso curso = cursoRepository.save(Curso.builder()
            .nome("Curso Listagem")
            .cargaHorariaComplementarExigida(100)
            .build());

        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome(PREFIXO + " Categoria")
            .tetoHoras(200)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .ativa(true)
            .build());

        alunoApto = salvarAluno(PREFIXO + " Ana Apta", "RF13L001", curso);
        alunoPendente = salvarAluno(PREFIXO + " Bruno Pendente", "RF13L002", curso);
        alunoSemCurso = salvarAluno(PREFIXO + " Carla Sem Curso", "RF13L003", null);

        Usuario coordenador = usuarioRepository.save(Usuario.builder()
            .nome(PREFIXO + " Coordenador")
            .email("rf13lst.coordenador@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_COORDENADOR)
            .build());

        salvarProtocolo(alunoApto, categoria, StatusProtocolo.APROVADO, new BigDecimal("60.00"));
        salvarProtocolo(alunoApto, categoria, StatusProtocolo.APROVADO, new BigDecimal("40.00"));
        salvarProtocolo(alunoPendente, categoria, StatusProtocolo.APROVADO, new BigDecimal("40.50"));
        salvarProtocolo(alunoPendente, categoria, StatusProtocolo.REJEITADO, new BigDecimal("80.00"));
        salvarProtocolo(alunoPendente, categoria, StatusProtocolo.AGUARDANDO_AUDITORIA, null);
        salvarProtocolo(alunoSemCurso, categoria, StatusProtocolo.APROVADO, new BigDecimal("30.00"));

        tokenCoordenador = jwtTokenProvider.gerarToken(coordenador.getEmail(), coordenador.getRole());
        tokenAluno = jwtTokenProvider.gerarToken(alunoApto.getEmail(), alunoApto.getRole());
    }

    @Test
    void listar_deveTrazerAlunosOrdenadosPorNomeComHorasAprovadasESituacao() throws Exception {
        mockMvc.perform(get(URL).param("termoBusca", PREFIXO.toLowerCase())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.content[0].id").value(alunoApto.getId()))
            .andExpect(jsonPath("$.content[0].matricula").value("RF13L001"))
            .andExpect(jsonPath("$.content[0].cursoNome").value("Curso Listagem"))
            .andExpect(jsonPath("$.content[0].cargaHorariaExigida").value(100))
            .andExpect(jsonPath("$.content[0].horasAprovadas").value(100))
            .andExpect(jsonPath("$.content[0].situacao").value("APTO"))
            .andExpect(jsonPath("$.content[1].id").value(alunoPendente.getId()))
            .andExpect(jsonPath("$.content[1].horasAprovadas").value(40))
            .andExpect(jsonPath("$.content[1].situacao").value("PENDENTE"))
            .andExpect(jsonPath("$.content[2].id").value(alunoSemCurso.getId()))
            .andExpect(jsonPath("$.content[2].cursoNome").doesNotExist())
            .andExpect(jsonPath("$.content[2].horasAprovadas").value(30))
            .andExpect(jsonPath("$.content[2].situacao").value("PENDENTE"));
    }

    @Test
    void listar_deveBuscarPorMatricula() throws Exception {
        mockMvc.perform(get(URL).param("termoBusca", "RF13L002")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(alunoPendente.getId()));
    }

    @Test
    void listar_deveFiltrarAptos() throws Exception {
        mockMvc.perform(get(URL).param("termoBusca", PREFIXO).param("situacao", "APTO")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(alunoApto.getId()));
    }

    @Test
    void listar_deveFiltrarPendentesIncluindoAlunoSemCurso() throws Exception {
        mockMvc.perform(get(URL).param("termoBusca", PREFIXO).param("situacao", "PENDENTE")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[0].id").value(alunoPendente.getId()))
            .andExpect(jsonPath("$.content[1].id").value(alunoSemCurso.getId()));
    }

    @Test
    void listar_devePaginar() throws Exception {
        mockMvc.perform(get(URL).param("termoBusca", PREFIXO).param("page", "1").param("size", "2")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenCoordenador))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.content[0].id").value(alunoSemCurso.getId()));
    }

    @Test
    void listar_deveUsarApenasDuasConsultasPorPagina() {
        entityManager.flush();
        entityManager.clear();
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean estavaHabilitado = estatisticas.isStatisticsEnabled();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        try {
            Page<AlunoResumoResponse> pagina = alunoListagemService.listar(PREFIXO, null, PageRequest.of(0, 2));

            assertThat(pagina.getContent()).hasSize(2);
            assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(2);
        } finally {
            estatisticas.setStatisticsEnabled(estavaHabilitado);
        }
    }

    @Test
    void listar_comTokenDeAluno_deveRetornar403() throws Exception {
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAluno))
            .andExpect(status().isForbidden());
    }

    @Test
    void listar_semToken_deveRetornar401() throws Exception {
        mockMvc.perform(get(URL))
            .andExpect(status().isUnauthorized());
    }

    private Usuario salvarAluno(String nome, String matricula, Curso curso) {
        return usuarioRepository.save(Usuario.builder()
            .nome(nome)
            .email(matricula.toLowerCase() + "@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .matricula(matricula)
            .curso(curso)
            .build());
    }

    private void salvarProtocolo(Usuario aluno, CategoriaAtividade categoria, StatusProtocolo status,
                                 BigDecimal cargaHorariaAproveitada) {
        protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(status)
            .cargaHorariaAproveitada(cargaHorariaAproveitada)
            .build());
    }
}
