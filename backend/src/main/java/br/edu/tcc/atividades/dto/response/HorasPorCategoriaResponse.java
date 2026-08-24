package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

public record HorasPorCategoriaResponse(
    String categoriaNome,
    BigDecimal horasAproveitadas,
    Integer tetoHoras
) {
}
