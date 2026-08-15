package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

public record SplitScreenResponse(
    Long protocoloId,
    String presignedUrl,
    String alunoNome,
    Long categoriaId,
    String categoriaNome,
    StatusProtocolo status,
    MotivoRevisao motivoRevisao,
    String instituicaoEmissora,
    LocalDate dataEvento,
    Integer cargaHorariaDeclarada,
    BigDecimal confiancaOcr
) {
}
