package br.edu.tcc.atividades.dto.response;

import br.edu.tcc.atividades.domain.enums.FaixaProgresso;

public record AlunosPorFaixaResponse(
    FaixaProgresso faixa,
    long quantidade
) {
}
