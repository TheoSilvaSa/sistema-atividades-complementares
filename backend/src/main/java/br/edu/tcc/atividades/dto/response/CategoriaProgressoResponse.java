package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;

public record CategoriaProgressoResponse(
    Long categoriaId,
    String nome,
    EixoAcademico eixo,
    Integer tetoHoras,
    BigDecimal horasAproveitadas,
    BigDecimal horasRestantes,
    boolean limiteAtingido,
    Integer limiteComprovantes,
    long emAnalise,
    boolean ativa
) {
}
