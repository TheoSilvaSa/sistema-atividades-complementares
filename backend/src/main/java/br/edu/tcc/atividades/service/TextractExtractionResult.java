package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.time.LocalDate;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;

public record TextractExtractionResult(
    String nomeAlunoDetectado,
    BigDecimal confiancaNome,
    Integer cargaHorariaDeclarada,
    BigDecimal confiancaCargaHoraria,
    LocalDate dataEvento,
    BigDecimal confiancaDataEvento,
    BigDecimal confiancaOcr,
    MotivoRevisao motivoRevisao
) {

    public static TextractExtractionResult indisponivel() {
        return new TextractExtractionResult(null, null, null, null, null, null, null, MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }
}
