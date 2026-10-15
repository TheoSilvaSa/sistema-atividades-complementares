package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

public record CategoriaMaisUsadaResponse(
    Long categoriaId,
    String nome,
    boolean ativa,
    BigDecimal horasAprovadas
) {
}
