package br.edu.tcc.atividades.domain.enums;

import java.math.BigDecimal;

public enum SituacaoAluno {
    APTO,
    PENDENTE;

    public static SituacaoAluno de(Integer cargaHorariaExigida, BigDecimal horasAprovadas) {
        if (cargaHorariaExigida == null || cargaHorariaExigida <= 0 || horasAprovadas == null) {
            return PENDENTE;
        }
        return horasAprovadas.compareTo(BigDecimal.valueOf(cargaHorariaExigida)) >= 0 ? APTO : PENDENTE;
    }
}
