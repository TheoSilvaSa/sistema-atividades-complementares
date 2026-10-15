package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.util.List;

import br.edu.tcc.atividades.domain.enums.SituacaoAluno;

public record DashboardAlunoResponse(
    Integer cargaHorariaComplementarExigida,
    BigDecimal totalHorasAproveitadas,
    BigDecimal percentualConcluido,
    SituacaoAluno situacao,
    List<HorasPorEixoResponse> horasPorEixo,
    List<CategoriaProgressoResponse> categorias
) {
}
