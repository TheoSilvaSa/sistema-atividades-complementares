package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;

public record CategoriaResponse(
    Long id,
    String nome,
    Integer tetoHoras,
    EixoAcademico eixoAcademico,
    ModoCalculoCategoria modoCalculo,
    BigDecimal percentualAproveitamento,
    BigDecimal horasFixasPorComprovante,
    Integer horasMinimasComprovante,
    Integer horasMaximasComprovante,
    boolean ativa
) {
}
