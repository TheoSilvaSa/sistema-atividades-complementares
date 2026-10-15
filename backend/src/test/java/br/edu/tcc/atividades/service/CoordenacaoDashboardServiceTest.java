package br.edu.tcc.atividades.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Limit;

import br.edu.tcc.atividades.domain.enums.FaixaProgresso;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.AlunosPorFaixaResponse;
import br.edu.tcc.atividades.dto.response.DashboardCoordenadorResponse;
import br.edu.tcc.atividades.dto.response.EnviosPorMesResponse;
import br.edu.tcc.atividades.dto.response.RevisoesPorMotivoResponse;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.HorasAprovadasPorCategoria;
import br.edu.tcc.atividades.repository.projection.QuantidadePorFaixa;
import br.edu.tcc.atividades.repository.projection.QuantidadePorMotivo;
import br.edu.tcc.atividades.repository.projection.QuantidadePorStatus;

class CoordenacaoDashboardServiceTest {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private ProtocoloRepository protocoloRepository;
    private UsuarioRepository usuarioRepository;
    private CoordenacaoDashboardService service;

    @BeforeEach
    void setUp() {
        protocoloRepository = mock(ProtocoloRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        Clock clock = Clock.fixed(Instant.parse("2026-10-15T15:00:00Z"), FUSO);
        service = new CoordenacaoDashboardService(protocoloRepository, usuarioRepository, clock);
        when(protocoloRepository.contarEnviosPorPeriodo(anyList())).thenReturn(Collections.nCopies(12, 0L));
    }

    @Test
    void dashboard_semDadosDeveTrazerTodasAsSeriesZeradas() {
        DashboardCoordenadorResponse resposta = service.dashboard();

        assertThat(resposta.totalPendentes()).isZero();
        assertThat(resposta.totalEmAnalise()).isZero();
        assertThat(resposta.totalAprovados()).isZero();
        assertThat(resposta.totalRejeitados()).isZero();
        assertThat(resposta.totalAlunosAptos()).isZero();
        assertThat(resposta.totalAlunosPendentes()).isZero();
        assertThat(resposta.totalDiretoAuditoria()).isZero();
        assertThat(resposta.alunosPorFaixa()).extracting(AlunosPorFaixaResponse::faixa)
            .containsExactly(FaixaProgresso.values());
        assertThat(resposta.alunosPorFaixa()).allSatisfy(item -> assertThat(item.quantidade()).isZero());
        assertThat(resposta.revisoesPorMotivo()).extracting(RevisoesPorMotivoResponse::motivo)
            .containsExactly(MotivoRevisao.values());
        assertThat(resposta.revisoesPorMotivo()).allSatisfy(item -> assertThat(item.quantidade()).isZero());
        assertThat(resposta.enviosPorMes()).hasSize(12)
            .allSatisfy(item -> assertThat(item.quantidade()).isZero());
        assertThat(resposta.categoriasMaisUsadas()).isEmpty();
    }

    @Test
    void dashboard_deveMontarOsCartoesPelaContagemAgrupadaPorStatus() {
        when(protocoloRepository.contarPorStatus()).thenReturn(List.of(
            new QuantidadePorStatus(StatusProtocolo.AGUARDANDO_AUDITORIA, 4),
            new QuantidadePorStatus(StatusProtocolo.REVISAO_NECESSARIA, 3),
            new QuantidadePorStatus(StatusProtocolo.APROVADO, 10),
            new QuantidadePorStatus(StatusProtocolo.REJEITADO, 2)));

        DashboardCoordenadorResponse resposta = service.dashboard();

        assertThat(resposta.totalPendentes()).isEqualTo(4);
        assertThat(resposta.totalEmAnalise()).isEqualTo(3);
        assertThat(resposta.totalAprovados()).isEqualTo(10);
        assertThat(resposta.totalRejeitados()).isEqualTo(2);
    }

    @Test
    void dashboard_aptosSaoAFaixaConcluidoEPendentesSaoTodasAsDemais() {
        when(usuarioRepository.contarAlunosPorFaixaDeProgresso()).thenReturn(List.of(
            faixa("DE_0_A_25", 5),
            faixa("DE_75_A_100", 2),
            faixa("CONCLUIDO", 3),
            faixa("SEM_CARGA_DEFINIDA", 1)));

        DashboardCoordenadorResponse resposta = service.dashboard();

        assertThat(resposta.totalAlunosAptos()).isEqualTo(3);
        assertThat(resposta.totalAlunosPendentes()).isEqualTo(8);
        assertThat(resposta.alunosPorFaixa()).extracting(AlunosPorFaixaResponse::quantidade)
            .containsExactly(5L, 0L, 0L, 2L, 3L, 1L);
    }

    @Test
    void dashboard_motivoNuloContaComoDiretoParaAuditoriaEOsDemaisPorMotivo() {
        when(protocoloRepository.contarPorMotivoRevisao()).thenReturn(List.of(
            new QuantidadePorMotivo(null, 7),
            new QuantidadePorMotivo(MotivoRevisao.DIVERGENCIA_DADOS_ALUNO, 2),
            new QuantidadePorMotivo(MotivoRevisao.BAIXA_CONFIANCA_OCR, 1)));

        DashboardCoordenadorResponse resposta = service.dashboard();

        assertThat(resposta.totalDiretoAuditoria()).isEqualTo(7);
        assertThat(resposta.revisoesPorMotivo()).extracting(RevisoesPorMotivoResponse::quantidade)
            .containsExactly(1L, 0L, 2L, 0L);
    }

    @Test
    void dashboard_categoriasMaisUsadasLimitadasADezComHorasTruncadas() {
        when(protocoloRepository.listarCategoriasComMaisHorasAprovadas(any(Limit.class))).thenReturn(List.of(
            new HorasAprovadasPorCategoria(1L, "Monitoria Acadêmica", true, new BigDecimal("120.75")),
            new HorasAprovadasPorCategoria(2L, "Categoria antiga", false, new BigDecimal("30.00"))));

        DashboardCoordenadorResponse resposta = service.dashboard();

        assertThat(resposta.categoriasMaisUsadas()).hasSize(2);
        assertThat(resposta.categoriasMaisUsadas().get(0).horasAprovadas()).isEqualByComparingTo("120");
        assertThat(resposta.categoriasMaisUsadas().get(1).ativa()).isFalse();
        ArgumentCaptor<Limit> limite = ArgumentCaptor.forClass(Limit.class);
        verify(protocoloRepository).listarCategoriasComMaisHorasAprovadas(limite.capture());
        assertThat(limite.getValue().max()).isEqualTo(10);
    }

    @Test
    @SuppressWarnings("unchecked")
    void dashboard_enviosPorMesUsaOsUltimosDozeMesesNoFusoDaInstituicao() {
        List<Long> quantidades = List.of(1L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 9L);
        when(protocoloRepository.contarEnviosPorPeriodo(anyList())).thenReturn(quantidades);

        DashboardCoordenadorResponse resposta = service.dashboard();

        ArgumentCaptor<List<Instant>> limites = ArgumentCaptor.forClass(List.class);
        verify(protocoloRepository).contarEnviosPorPeriodo(limites.capture());
        assertThat(limites.getValue()).hasSize(13);
        assertThat(limites.getValue().get(0)).isEqualTo(Instant.parse("2025-11-01T03:00:00Z"));
        assertThat(limites.getValue().get(12)).isEqualTo(Instant.parse("2026-11-01T03:00:00Z"));

        assertThat(resposta.enviosPorMes()).first().isEqualTo(new EnviosPorMesResponse(2025, 11, 1));
        assertThat(resposta.enviosPorMes()).last().isEqualTo(new EnviosPorMesResponse(2026, 10, 9));
    }

    private static QuantidadePorFaixa faixa(String faixa, long quantidade) {
        return new QuantidadePorFaixa() {
            @Override
            public String getFaixa() {
                return faixa;
            }

            @Override
            public long getQuantidade() {
                return quantidade;
            }
        };
    }
}
