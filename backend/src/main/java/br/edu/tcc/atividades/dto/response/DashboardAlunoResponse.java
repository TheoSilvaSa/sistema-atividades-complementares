package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record DashboardAlunoResponse(
    Integer cargaHorariaComplementarExigida,
    BigDecimal totalHorasAproveitadas,
    BigDecimal percentualConcluido,
    List<HorasPorCategoriaResponse> distribuicaoPorCategoria
) {
}
