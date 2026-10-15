package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.CategoriaProgressoResponse;
import br.edu.tcc.atividades.dto.response.DashboardAlunoResponse;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

@SpringBootTest
@ActiveProfiles({"dev", "test"})
@Transactional
class AlunoDashboardServiceIntegrationTest {

    @Autowired
    private AlunoDashboardService alunoDashboardService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CursoRepository cursoRepository;

    @Autowired
    private CategoriaAtividadeRepository categoriaAtividadeRepository;

    @Autowired
    private ProtocoloRepository protocoloRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void dashboard_alunoSemEnviosDeveListarTodasAsCategoriasAtivasZeradas() {
        Usuario aluno = salvarAluno("PAINEL001");
        entityManager.flush();

        DashboardAlunoResponse resposta = alunoDashboardService.dashboard(aluno.getEmail());

        assertThat(resposta.categorias()).hasSize(categoriaAtividadeRepository.findByAtivaTrue().size());
        assertThat(resposta.categorias()).allSatisfy(categoria -> {
            assertThat(categoria.ativa()).isTrue();
            assertThat(categoria.horasAproveitadas()).isEqualByComparingTo("0");
            assertThat(categoria.emAnalise()).isZero();
        });
        assertThat(resposta.horasPorEixo()).hasSize(3);
        assertThat(resposta.totalHorasAproveitadas()).isEqualByComparingTo("0");
        assertThat(resposta.categorias()).filteredOn(c -> c.nome().equals("Monitoria Acadêmica"))
            .singleElement()
            .satisfies(c -> assertThat(c.limiteComprovantes()).isEqualTo(1));
        assertThat(resposta.categorias()).filteredOn(c -> c.nome().startsWith("Participação em seminários"))
            .hasSize(2)
            .allSatisfy(c -> assertThat(c.tetoHoras()).isNull());
    }

    @Test
    void dashboard_deveSomarAprovadasContarEmAnaliseEFiltrarCategoriasInativas() {
        Usuario aluno = salvarAluno("PAINEL002");
        Usuario outroAluno = salvarAluno("PAINEL003");

        CategoriaAtividade comTeto = salvarCategoria("Painel com teto", 40, true);
        CategoriaAtividade semLimite = salvarCategoria("Painel sem limite", null, true);
        CategoriaAtividade inativaComHoras = salvarCategoria("Painel inativa com horas", 40, false);
        CategoriaAtividade inativaEmAnalise = salvarCategoria("Painel inativa em análise", 40, false);
        CategoriaAtividade inativaRejeitada = salvarCategoria("Painel inativa rejeitada", 40, false);
        salvarCategoria("Painel inativa vazia", 40, false);

        salvarProtocolo(aluno, comTeto, StatusProtocolo.APROVADO, "30.00");
        salvarProtocolo(aluno, comTeto, StatusProtocolo.APROVADO, "15.50");
        salvarProtocolo(aluno, comTeto, StatusProtocolo.REJEITADO, "0");
        salvarProtocolo(aluno, comTeto, StatusProtocolo.AGUARDANDO_AUDITORIA, null);
        salvarProtocolo(aluno, comTeto, StatusProtocolo.REVISAO_NECESSARIA, null);
        salvarProtocolo(aluno, semLimite, StatusProtocolo.APROVADO, "120.00");
        salvarProtocolo(aluno, inativaComHoras, StatusProtocolo.APROVADO, "10.00");
        salvarProtocolo(aluno, inativaEmAnalise, StatusProtocolo.REVISAO_NECESSARIA, null);
        salvarProtocolo(aluno, inativaRejeitada, StatusProtocolo.REJEITADO, "0");
        salvarProtocolo(outroAluno, comTeto, StatusProtocolo.APROVADO, "40.00");
        salvarProtocolo(outroAluno, semLimite, StatusProtocolo.AGUARDANDO_AUDITORIA, null);

        entityManager.flush();
        entityManager.clear();
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean estavaHabilitado = estatisticas.isStatisticsEnabled();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        DashboardAlunoResponse resposta;
        try {
            resposta = alunoDashboardService.dashboard(aluno.getEmail());
            assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(3);
        } finally {
            estatisticas.setStatisticsEnabled(estavaHabilitado);
        }

        Map<String, CategoriaProgressoResponse> porNome = resposta.categorias().stream()
            .collect(Collectors.toMap(CategoriaProgressoResponse::nome, Function.identity()));

        assertThat(porNome.get("Painel com teto")).satisfies(c -> {
            assertThat(c.horasAproveitadas()).isEqualByComparingTo("45");
            assertThat(c.horasRestantes()).isEqualByComparingTo("0");
            assertThat(c.limiteAtingido()).isTrue();
            assertThat(c.emAnalise()).isEqualTo(2);
        });
        assertThat(porNome.get("Painel sem limite")).satisfies(c -> {
            assertThat(c.horasAproveitadas()).isEqualByComparingTo("120");
            assertThat(c.horasRestantes()).isNull();
            assertThat(c.emAnalise()).isZero();
        });
        assertThat(porNome.get("Painel inativa com horas")).satisfies(c -> {
            assertThat(c.ativa()).isFalse();
            assertThat(c.horasAproveitadas()).isEqualByComparingTo("10");
        });
        assertThat(porNome.get("Painel inativa em análise")).satisfies(c -> {
            assertThat(c.ativa()).isFalse();
            assertThat(c.emAnalise()).isEqualTo(1);
        });
        assertThat(porNome).doesNotContainKeys("Painel inativa rejeitada", "Painel inativa vazia");

        assertThat(resposta.totalHorasAproveitadas()).isEqualByComparingTo("175");
        assertThat(resposta.percentualConcluido()).isEqualByComparingTo("87");
        assertThat(resposta.horasPorEixo()).filteredOn(e -> e.eixo() == EixoAcademico.EXTENSAO)
            .singleElement()
            .satisfies(e -> assertThat(e.horasAproveitadas()).isEqualByComparingTo("175"));
    }

    private Usuario salvarAluno(String matricula) {
        Curso curso = cursoRepository.save(Curso.builder().nome("Curso " + matricula).cargaHorariaComplementarExigida(200).build());
        return usuarioRepository.save(Usuario.builder()
            .nome("Aluno " + matricula)
            .email(matricula.toLowerCase() + "@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .matricula(matricula)
            .curso(curso)
            .build());
    }

    private CategoriaAtividade salvarCategoria(String nome, Integer teto, boolean ativa) {
        return categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome(nome)
            .tetoHoras(teto)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .ativa(ativa)
            .build());
    }

    private void salvarProtocolo(Usuario aluno, CategoriaAtividade categoria, StatusProtocolo status, String horas) {
        protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(status)
            .cargaHorariaAproveitada(horas == null ? null : new BigDecimal(horas))
            .build());
    }
}
