package br.edu.tcc.atividades.service;

import java.math.BigDecimal;
import java.time.LocalDate;

import br.edu.tcc.atividades.domain.enums.MotivoRevisao;

public record TextractExtractionResult(
    String instituicaoEmissora,
    LocalDate dataEvento,
    Integer cargaHorariaDeclarada,
    BigDecimal confiancaOcr,
    MotivoRevisao motivoRevisao
) {

    public static TextractExtractionResult indisponivel() {
        return new TextractExtractionResult(null, null, null, null, MotivoRevisao.TEXTRACT_INDISPONIVEL);
    }
}
