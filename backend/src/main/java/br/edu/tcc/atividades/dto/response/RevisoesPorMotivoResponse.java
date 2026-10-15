package br.edu.tcc.atividades.dto.response;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;

public record RevisoesPorMotivoResponse(
    MotivoRevisao motivo,
    long quantidade
) {
}
