package br.edu.tcc.atividades.dto.response;

import java.util.List;

public record DashboardCoordenadorResponse(
    long totalPendentes,
    long totalEmAnalise,
    long totalAprovados,
    long totalRejeitados,
    long totalAlunosAptos,
    long totalAlunosPendentes,
    List<AlunosPorFaixaResponse> alunosPorFaixa,
    List<CategoriaMaisUsadaResponse> categoriasMaisUsadas,
    List<EnviosPorMesResponse> enviosPorMes,
    long totalDiretoAuditoria,
    List<RevisoesPorMotivoResponse> revisoesPorMotivo
) {
}
