package br.edu.tcc.atividades.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record SimulacaoRecalculoRequest(

    @NotNull(message = "Categoria é obrigatória")
    Long categoriaId,

    @NotNull(message = "Carga horária é obrigatória")
    @Positive(message = "Carga horária deve ser positiva")
    Integer cargaHorariaDeclarada
) {
}
