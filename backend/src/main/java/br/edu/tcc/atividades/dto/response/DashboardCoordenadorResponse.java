package br.edu.tcc.atividades.dto.response;

public record DashboardCoordenadorResponse(
    long totalPendentes,
    long totalEmAnalise,
    long totalAprovados,
    long totalRejeitados,
    long totalAlunosAptos,
    long totalAlunosPendentes
) {
}
