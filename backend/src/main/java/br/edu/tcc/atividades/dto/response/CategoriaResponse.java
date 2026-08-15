package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

public record CategoriaResponse(
    Long id,
    String nome,
    Integer tetoHoras,
    BigDecimal percentualAproveitamento,
    boolean ativa
) {
}
