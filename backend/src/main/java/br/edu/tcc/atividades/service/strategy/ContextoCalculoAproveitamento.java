package br.edu.tcc.atividades.service.strategy;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;

public record ContextoCalculoAproveitamento(
    Integer cargaHorariaLida,
    CategoriaAtividade categoria,
    BigDecimal horasAcumuladasNaCategoria,
    BigDecimal horasAcumuladasTotalCurso,
    Integer cargaHorariaComplementarExigida
) {
}
