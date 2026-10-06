package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

public record SplitScreenResponse(
    Long protocoloId,
    String presignedUrl,
    String alunoNome,
    Long alunoId,
    Long categoriaId,
    String categoriaNome,
    StatusProtocolo status,
    MotivoRevisao motivoRevisao,
    String nomeAlunoDetectado,
    BigDecimal confiancaNome,
    Integer cargaHorariaDetectada,
    BigDecimal confiancaCargaHoraria,
    LocalDate dataEvento,
    BigDecimal confiancaDataEvento,
    BigDecimal confiancaOcr,
    BigDecimal cargaHorariaAproveitada,
    Instant dataAtualizacao,
    String justificativaDecisao,
    String avaliadoPorNome
) {
}
