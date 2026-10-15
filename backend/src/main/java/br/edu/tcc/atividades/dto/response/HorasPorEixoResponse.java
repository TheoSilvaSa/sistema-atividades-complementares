package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;

public record HorasPorEixoResponse(
    EixoAcademico eixo,
    BigDecimal horasAproveitadas
) {
}
