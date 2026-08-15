package br.edu.tcc.atividades.dto.request;

import jakarta.validation.constraints.NotNull;

public record UploadCertificadoRequest(

    @NotNull(message = "Categoria é obrigatória")
    Long categoriaId
) {
}
