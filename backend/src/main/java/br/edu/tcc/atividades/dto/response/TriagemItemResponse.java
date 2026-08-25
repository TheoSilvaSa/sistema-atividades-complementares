package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.time.Instant;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

public record TriagemItemResponse(
    Long protocoloId,
    String alunoNome,
    String alunoMatricula,
    String categoriaNome,
    StatusProtocolo status,
    MotivoRevisao motivoRevisao,
    Integer cargaHorariaDeclarada,
    BigDecimal cargaHorariaAproveitada,
    Instant dataEnvio,
    Instant dataAtualizacao,
    String justificativaDecisao,
    String avaliadoPorNome
) {
}
