package br.edu.tcc.atividades.repository.projection;

import java.math.BigDecimal;

public record HorasAprovadasPorCategoria(
    Long categoriaId,
    String nome,
    boolean ativa,
    BigDecimal horasAprovadas
) {
}
