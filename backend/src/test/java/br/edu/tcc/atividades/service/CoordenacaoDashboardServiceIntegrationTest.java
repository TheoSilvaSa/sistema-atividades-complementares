package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.entity.Curso;
import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.FaixaProgresso;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.AlunosPorFaixaResponse;
import br.edu.tcc.atividades.dto.response.CategoriaMaisUsadaResponse;
import br.edu.tcc.atividades.dto.response.DashboardCoordenadorResponse;
import br.edu.tcc.atividades.dto.response.RevisoesPorMotivoResponse;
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
    void dashboard_deveDistribuirAlunosPorFaixaComAMesmaRegraDeAptoDaListagem() {
        DashboardCoordenadorResponse antes = coordenacaoDashboardService.dashboard();

        Curso curso = cursoRepository.save(Curso.builder().nome("Curso Dashboard").cargaHorariaComplementarExigida(100).build());
        Curso cursoSemCarga = cursoRepository.save(Curso.builder().nome("Curso Sem Carga").cargaHorariaComplementarExigida(0).build());
        CategoriaAtividade categoria = salvarCategoria("Faixas Dashboard Categoria", true);

        salvarAluno("FAIXA001", curso);
        salvarAlunoComHoras("FAIXA002", curso, categoria, "24.99");
        salvarAlunoComHoras("FAIXA003", curso, categoria, "25.00");
        salvarAlunoComHoras("FAIXA004", curso, categoria, "49.99");
        salvarAlunoComHoras("FAIXA005", curso, categoria, "50.00");
        salvarAlunoComHoras("FAIXA006", curso, categoria, "75.00");
        salvarAlunoComHoras("FAIXA007", curso, categoria, "99.99");
        salvarAlunoComHoras("FAIXA008", curso, categoria, "100.00");
        Usuario acima = salvarAlunoComHoras("FAIXA009", curso, categoria, "60.00");
        salvarProtocolo(acima, categoria, StatusProtocolo.APROVADO, null, "90.00");
        Usuario comRejeitado = salvarAlunoComHoras("FAIXA010", curso, categoria, "10.00");
        salvarProtocolo(comRejeitado, categoria, StatusProtocolo.REJEITADO, null, "0");
        salvarAluno("FAIXA011", null);
        salvarAlunoComHoras("FAIXA012", cursoSemCarga, categoria, "10.00");

        entityManager.flush();
        entityManager.clear();
        DashboardCoordenadorResponse depois = dashboardContandoConsultas(5);

        Map<FaixaProgresso, Long> delta = deltaPorFaixa(antes, depois);
        assertThat(delta).containsExactlyInAnyOrderEntriesOf(Map.of(
            FaixaProgresso.DE_0_A_25, 3L,
            FaixaProgresso.DE_25_A_50, 2L,
            FaixaProgresso.DE_50_A_75, 1L,
            FaixaProgresso.DE_75_A_100, 2L,
            FaixaProgresso.CONCLUIDO, 2L,
            FaixaProgresso.SEM_CARGA_DEFINIDA, 2L));

        assertThat(depois.totalAlunosAptos() - antes.totalAlunosAptos()).isEqualTo(2);
        assertThat(depois.totalAlunosPendentes() - antes.totalAlunosPendentes()).isEqualTo(10);
        assertThat(depois.totalAlunosAptos())
            .isEqualTo(usuarioRepository.listarAlunosComHorasAprovadas(null, true, PageRequest.of(0, 1)).getTotalElements());
        assertThat(depois.totalAlunosPendentes())
            .isEqualTo(usuarioRepository.listarAlunosComHorasAprovadas(null, false, PageRequest.of(0, 1)).getTotalElements());
    }

    @Test
    void dashboard_deveContarStatusEManterOMotivoDaRevisaoDepoisDaDecisao() {
        DashboardCoordenadorResponse antes = coordenacaoDashboardService.dashboard();

        Usuario aluno = salvarAluno("MOTIVO001", null);
        CategoriaAtividade categoria = salvarCategoria("Motivos Dashboard Categoria", true);
        salvarProtocolo(aluno, categoria, StatusProtocolo.AGUARDANDO_AUDITORIA, null, null);
        salvarProtocolo(aluno, categoria, StatusProtocolo.APROVADO, null, "10.00");
        salvarProtocolo(aluno, categoria, StatusProtocolo.REVISAO_NECESSARIA, MotivoRevisao.BAIXA_CONFIANCA_OCR, null);
        salvarProtocolo(aluno, categoria, StatusProtocolo.APROVADO, MotivoRevisao.BAIXA_CONFIANCA_OCR, "10.00");
        salvarProtocolo(aluno, categoria, StatusProtocolo.REJEITADO, MotivoRevisao.DIVERGENCIA_DADOS_ALUNO, "0");
        salvarProtocolo(aluno, categoria, StatusProtocolo.REJEITADO, MotivoRevisao.TEXTRACT_INDISPONIVEL, "0");

        entityManager.flush();
        DashboardCoordenadorResponse depois = coordenacaoDashboardService.dashboard();

        assertThat(depois.totalPendentes() - antes.totalPendentes()).isEqualTo(1);
        assertThat(depois.totalEmAnalise() - antes.totalEmAnalise()).isEqualTo(1);
        assertThat(depois.totalAprovados() - antes.totalAprovados()).isEqualTo(2);
        assertThat(depois.totalRejeitados() - antes.totalRejeitados()).isEqualTo(2);
        assertThat(depois.totalDiretoAuditoria() - antes.totalDiretoAuditoria()).isEqualTo(2);
        assertThat(deltaPorMotivo(antes, depois)).containsExactlyInAnyOrderEntriesOf(Map.of(
            MotivoRevisao.BAIXA_CONFIANCA_OCR, 2L,
            MotivoRevisao.CARGA_HORARIA_NAO_IDENTIFICADA, 0L,
            MotivoRevisao.DIVERGENCIA_DADOS_ALUNO, 1L,
            MotivoRevisao.TEXTRACT_INDISPONIVEL, 1L));
    }

    @Test
    void dashboard_categoriasMaisUsadasDevemSerAsDezComMaisHorasAprovadas() {
        Usuario aluno = salvarAluno("RANKING001", null);
        IntStream.rangeClosed(1, 11).forEach(i -> {
            CategoriaAtividade categoria = salvarCategoria(String.format("Ranking %02d", i), i != 3);
            salvarProtocolo(aluno, categoria, StatusProtocolo.APROVADO, null, (90000 + i * 100) + ".50");
            salvarProtocolo(aluno, categoria, StatusProtocolo.APROVADO, null, "90000.00");
            salvarProtocolo(aluno, categoria, StatusProtocolo.REJEITADO, null, "99999.00");
        });
        CategoriaAtividade empatada = salvarCategoria("Ranking 00 empate", true);
        salvarProtocolo(aluno, empatada, StatusProtocolo.APROVADO, null, "91100.50");
        salvarProtocolo(aluno, empatada, StatusProtocolo.APROVADO, null, "90000.00");

        entityManager.flush();
        DashboardCoordenadorResponse resposta = coordenacaoDashboardService.dashboard();

        assertThat(resposta.categoriasMaisUsadas()).extracting(CategoriaMaisUsadaResponse::nome)
            .containsExactly("Ranking 00 empate", "Ranking 11", "Ranking 10", "Ranking 09", "Ranking 08",
                "Ranking 07", "Ranking 06", "Ranking 05", "Ranking 04", "Ranking 03");
        assertThat(resposta.categoriasMaisUsadas().get(1).horasAprovadas()).isEqualByComparingTo("181100");
        assertThat(resposta.categoriasMaisUsadas().get(9).ativa()).isFalse();
    }

    private DashboardCoordenadorResponse dashboardContandoConsultas(int esperadas) {
        Statistics estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean estavaHabilitado = estatisticas.isStatisticsEnabled();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        try {
            DashboardCoordenadorResponse resposta = coordenacaoDashboardService.dashboard();
            assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(esperadas);
            return resposta;
        } finally {
            estatisticas.setStatisticsEnabled(estavaHabilitado);
        }
    }

    private static Map<FaixaProgresso, Long> deltaPorFaixa(DashboardCoordenadorResponse antes, DashboardCoordenadorResponse depois) {
        Map<FaixaProgresso, Long> anterior = antes.alunosPorFaixa().stream()
            .collect(Collectors.toMap(AlunosPorFaixaResponse::faixa, AlunosPorFaixaResponse::quantidade));
        return depois.alunosPorFaixa().stream()
            .collect(Collectors.toMap(AlunosPorFaixaResponse::faixa, item -> item.quantidade() - anterior.get(item.faixa())));
    }

    private static Map<MotivoRevisao, Long> deltaPorMotivo(DashboardCoordenadorResponse antes, DashboardCoordenadorResponse depois) {
        Map<MotivoRevisao, Long> anterior = antes.revisoesPorMotivo().stream()
            .collect(Collectors.toMap(RevisoesPorMotivoResponse::motivo, RevisoesPorMotivoResponse::quantidade));
        return depois.revisoesPorMotivo().stream()
            .collect(Collectors.toMap(RevisoesPorMotivoResponse::motivo, item -> item.quantidade() - anterior.get(item.motivo())));
    }

    private CategoriaAtividade salvarCategoria(String nome, boolean ativa) {
        return categoriaAtividadeRepository.save(CategoriaAtividade.builder()
            .nome(nome)
            .tetoHoras(null)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal("100.00"))
            .ativa(ativa)
            .build());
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

    private Usuario salvarAlunoComHoras(String matricula, Curso curso, CategoriaAtividade categoria, String horas) {
        Usuario aluno = salvarAluno(matricula, curso);
        salvarProtocolo(aluno, categoria, StatusProtocolo.APROVADO, null, horas);
        return aluno;
    }

    private void salvarProtocolo(Usuario aluno, CategoriaAtividade categoria, StatusProtocolo status,
                                 MotivoRevisao motivo, String horas) {
        protocoloRepository.save(Protocolo.builder()
            .aluno(aluno)
            .categoria(categoria)
            .status(status)
            .motivoRevisao(motivo)
            .cargaHorariaAproveitada(horas == null ? null : new BigDecimal(horas))
            .build());
    }
}
