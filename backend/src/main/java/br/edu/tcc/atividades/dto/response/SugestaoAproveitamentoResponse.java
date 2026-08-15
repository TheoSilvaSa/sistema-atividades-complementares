package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.StatusPreliminarSugestao;

public record SugestaoAproveitamentoResponse(
    BigDecimal horasAproveitaveisSugeridas,
    StatusPreliminarSugestao statusPreliminar,
    BigDecimal saldoRestanteCategoria,
    BigDecimal saldoRestanteCurso
) {
}
