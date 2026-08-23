package br.edu.tcc.atividades.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CursoRequest(

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
    String nome,

    @NotNull(message = "Carga horária complementar exigida é obrigatória")
    @Positive(message = "Carga horária complementar exigida deve ser positiva")
    Integer cargaHorariaComplementarExigida
) {
}
