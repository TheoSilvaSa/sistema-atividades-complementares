package br.edu.tcc.atividades.dto.request;

import jakarta.validation.constraints.NotNull;

public record AtivarCategoriaRequest(

    @NotNull(message = "Campo 'ativa' é obrigatório")
    Boolean ativa
) {
}
