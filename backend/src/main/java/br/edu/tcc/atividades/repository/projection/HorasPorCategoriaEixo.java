package br.edu.tcc.atividades.repository.projection;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;

public record HorasPorCategoriaEixo(
    String categoriaNome,
    EixoAcademico eixoAcademico,
    BigDecimal horasAprovadas,
    Integer tetoHoras
) {
}
