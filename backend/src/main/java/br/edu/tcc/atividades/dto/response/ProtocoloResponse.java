package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

public record ProtocoloResponse(
    Long id,
    String categoriaNome,
    StatusProtocolo status,
    MotivoRevisao motivoRevisao,
    Integer cargaHorariaDeclarada,
    BigDecimal cargaHorariaAproveitada,
    String justificativaDecisao,
    Instant dataEnvio,
    Instant dataAtualizacao
) {
}
