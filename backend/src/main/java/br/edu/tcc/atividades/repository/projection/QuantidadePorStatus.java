package br.edu.tcc.atividades.repository.projection;

import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

public record QuantidadePorStatus(
    StatusProtocolo status,
    long quantidade
) {
}
