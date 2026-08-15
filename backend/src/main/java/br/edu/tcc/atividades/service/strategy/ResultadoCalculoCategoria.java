package br.edu.tcc.atividades.service.strategy;

import java.math.BigDecimal;

public record ResultadoCalculoCategoria(
    BigDecimal horasAproveitaveis,
    boolean tetoCategoriaExcedido
) {
}
