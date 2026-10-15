package br.edu.tcc.atividades.service;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.enums.FaixaProgresso;
import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.AlunosPorFaixaResponse;
import br.edu.tcc.atividades.dto.response.CategoriaMaisUsadaResponse;
import br.edu.tcc.atividades.dto.response.DashboardCoordenadorResponse;
import br.edu.tcc.atividades.dto.response.EnviosPorMesResponse;
import br.edu.tcc.atividades.dto.response.RevisoesPorMotivoResponse;
import br.edu.tcc.atividades.repository.ProtocoloRepository;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.repository.projection.QuantidadePorFaixa;
import br.edu.tcc.atividades.repository.projection.QuantidadePorMotivo;
import br.edu.tcc.atividades.repository.projection.QuantidadePorStatus;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CoordenacaoDashboardService {

    private static final int MESES_ENVIOS = 12;
    private static final int LIMITE_CATEGORIAS_MAIS_USADAS = 10;

    private final ProtocoloRepository protocoloRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public DashboardCoordenadorResponse dashboard() {
        Map<StatusProtocolo, Long> porStatus = new EnumMap<>(StatusProtocolo.class);
        for (QuantidadePorStatus item : protocoloRepository.contarPorStatus()) {
            porStatus.put(item.status(), item.quantidade());
        }

        List<AlunosPorFaixaResponse> alunosPorFaixa = alunosPorFaixa();
        long totalAlunos = alunosPorFaixa.stream().mapToLong(AlunosPorFaixaResponse::quantidade).sum();
        long totalAlunosAptos = alunosPorFaixa.stream()
            .filter(item -> item.faixa() == FaixaProgresso.CONCLUIDO)
            .mapToLong(AlunosPorFaixaResponse::quantidade)
            .sum();

        long totalDiretoAuditoria = 0;
        Map<MotivoRevisao, Long> porMotivo = new EnumMap<>(MotivoRevisao.class);
        for (QuantidadePorMotivo item : protocoloRepository.contarPorMotivoRevisao()) {
            if (item.motivo() == null) {
                totalDiretoAuditoria = item.quantidade();
            } else {
                porMotivo.put(item.motivo(), item.quantidade());
            }
        }

        return new DashboardCoordenadorResponse(
            porStatus.getOrDefault(StatusProtocolo.AGUARDANDO_AUDITORIA, 0L),
            porStatus.getOrDefault(StatusProtocolo.REVISAO_NECESSARIA, 0L),
            porStatus.getOrDefault(StatusProtocolo.APROVADO, 0L),
            porStatus.getOrDefault(StatusProtocolo.REJEITADO, 0L),
            totalAlunosAptos,
            totalAlunos - totalAlunosAptos,
            alunosPorFaixa,
            categoriasMaisUsadas(),
            enviosPorMes(),
            totalDiretoAuditoria,
            Arrays.stream(MotivoRevisao.values())
                .map(motivo -> new RevisoesPorMotivoResponse(motivo, porMotivo.getOrDefault(motivo, 0L)))
                .toList());
    }

    private List<AlunosPorFaixaResponse> alunosPorFaixa() {
        Map<FaixaProgresso, Long> porFaixa = new EnumMap<>(FaixaProgresso.class);
        for (QuantidadePorFaixa item : usuarioRepository.contarAlunosPorFaixaDeProgresso()) {
            porFaixa.put(FaixaProgresso.valueOf(item.getFaixa()), item.getQuantidade());
        }
        return Arrays.stream(FaixaProgresso.values())
            .map(faixa -> new AlunosPorFaixaResponse(faixa, porFaixa.getOrDefault(faixa, 0L)))
            .toList();
    }

    private List<CategoriaMaisUsadaResponse> categoriasMaisUsadas() {
        return protocoloRepository.listarCategoriasComMaisHorasAprovadas(Limit.of(LIMITE_CATEGORIAS_MAIS_USADAS)).stream()
            .map(item -> new CategoriaMaisUsadaResponse(
                item.categoriaId(), item.nome(), item.ativa(), item.horasAprovadas().setScale(0, RoundingMode.FLOOR)))
            .toList();
    }

    private List<EnviosPorMesResponse> enviosPorMes() {
        YearMonth primeiroMes = YearMonth.now(clock).minusMonths(MESES_ENVIOS - 1L);
        List<Instant> limites = IntStream.rangeClosed(0, MESES_ENVIOS)
            .mapToObj(i -> primeiroMes.plusMonths(i).atDay(1).atStartOfDay(clock.getZone()).toInstant())
            .toList();
        List<Long> quantidades = protocoloRepository.contarEnviosPorPeriodo(limites);

        return IntStream.range(0, MESES_ENVIOS)
            .mapToObj(i -> {
                YearMonth mes = primeiroMes.plusMonths(i);
                return new EnviosPorMesResponse(mes.getYear(), mes.getMonthValue(), quantidades.get(i));
            })
            .toList();
    }
}
