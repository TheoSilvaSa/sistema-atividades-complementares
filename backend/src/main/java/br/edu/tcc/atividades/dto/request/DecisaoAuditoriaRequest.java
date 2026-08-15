package br.edu.tcc.atividades.dto.request;

import br.edu.tcc.atividades.domain.enums.AcaoAuditoria;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record DecisaoAuditoriaRequest(

    @NotNull(message = "Ação é obrigatória")
    AcaoAuditoria acao,

    Long categoriaId,

    @Positive(message = "Carga horária deve ser positiva")
    Integer cargaHorariaDeclarada,

    @Size(max = 1000, message = "Justificativa deve ter no máximo 1000 caracteres")
    String justificativa
) {
}
