package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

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
import br.edu.tcc.atividades.dto.response.DashboardCoordenadorResponse;
import br.edu.tcc.atividades.repository.CategoriaAtividadeRepository;
import br.edu.tcc.atividades.repository.CursoRepository;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

@SpringBootTest
@ActiveProfiles({"dev", "test"})
@Transactional
class CoordenacaoDashboardServiceIntegrationTest {

    @Autowired
    private CoordenacaoDashboardService coordenacaoDashboardService;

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
    void dashboard_deveContarAptosEPendentesComAMesmaRegraDaListagem() {
        DashboardCoordenadorResponse antes = coordenacaoDashboardService.dashboard();

        Curso curso = cursoRepository.save(Curso.builder().nome("Curso Dashboard").cargaHorariaComplementarExigida(100).build());
        Curso cursoSemCarga = cursoRepository.save(Curso.builder().nome("Curso Sem Carga").cargaHorariaComplementarExigida(0).build());
        CategoriaAtividade categoria = categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome("RF13 Dashboard Categoria")
            .tetoHoras(200)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .ativa(true)
            .build());

        Usuario apto = salvarAluno("RF13D001", curso);
        Usuario aptoNoLimite = salvarAluno("RF13D002", curso);
        Usuario pendente = salvarAluno("RF13D003", curso);
        salvarAluno("RF13D004", null);
        Usuario comCursoSemCarga = salvarAluno("RF13D005", cursoSemCarga);

        salvarProtocolo(apto, categoria, StatusProtocolo.APROVADO, "150.00");
        salvarProtocolo(aptoNoLimite, categoria, StatusProtocolo.APROVADO, "60.00");
        salvarProtocolo(aptoNoLimite, categoria, StatusProtocolo.APROVADO, "40.00");
        salvarProtocolo(pendente, categoria, StatusProtocolo.APROVADO, "99.00");
        salvarProtocolo(pendente, categoria, StatusProtocolo.REJEITADO, "50.00");
        salvarProtocolo(comCursoSemCarga, categoria, StatusProtocolo.APROVADO, "10.00");

        entityManager.flush();
        entityManager.clear();
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean estavaHabilitado = estatisticas.isStatisticsEnabled();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        DashboardCoordenadorResponse depois;
        try {
            depois = coordenacaoDashboardService.dashboard();
            assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(6);
        } finally {
            estatisticas.setStatisticsEnabled(estavaHabilitado);
        }

        assertThat(depois.totalAlunosAptos() - antes.totalAlunosAptos()).isEqualTo(2);
        assertThat(depois.totalAlunosPendentes() - antes.totalAlunosPendentes()).isEqualTo(3);
        assertThat(depois.totalAprovados() - antes.totalAprovados()).isEqualTo(5);
        assertThat(depois.totalRejeitados() - antes.totalRejeitados()).isEqualTo(1);
    }

    private Usuario salvarAluno(String matricula, Curso curso) {
        return usuarioRepository.save(Usuario.builder()
            .nome("Aluno " + matricula)
            .email(matricula.toLowerCase() + "@teste.com")
            .senhaHash("hash")
            .role(Role.ROLE_ALUNO)
            .matricula(matricula)
            .curso(curso)
            .build());
    }

    private void salvarProtocolo(Usuario aluno, CategoriaAtividade categoria, StatusProtocolo status, String horas) {
        protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(status)
            .cargaHorariaAproveitada(new BigDecimal(horas))
            .build());
    }
}
