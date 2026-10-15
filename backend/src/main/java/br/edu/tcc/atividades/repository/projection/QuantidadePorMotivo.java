package br.edu.tcc.atividades.repository.projection;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;

public record QuantidadePorMotivo(
    MotivoRevisao motivo,
    long quantidade
) {
}
