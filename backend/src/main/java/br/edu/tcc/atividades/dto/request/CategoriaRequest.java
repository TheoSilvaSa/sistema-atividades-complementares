package br.edu.tcc.atividades.dto.request;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CategoriaRequest(

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
    String nome,

    @NotNull(message = "Teto de horas é obrigatório")
    @Positive(message = "Teto de horas deve ser positivo")
    Integer tetoHoras,

    @NotNull(message = "Eixo acadêmico é obrigatório")
    EixoAcademico eixoAcademico,

    @NotNull(message = "Modo de cálculo é obrigatório")
    ModoCalculoCategoria modoCalculo,

    @DecimalMin(value = "0.0", message = "Percentual não pode ser negativo")
    @DecimalMax(value = "100.0", message = "Percentual não pode ultrapassar 100")
    BigDecimal percentualAproveitamento,

    @Positive(message = "Horas fixas devem ser positivas")
    BigDecimal horasFixasPorComprovante,

    @Positive(message = "Horas mínimas do comprovante devem ser positivas")
    Integer horasMinimasComprovante,

    @Positive(message = "Horas máximas do comprovante devem ser positivas")
    Integer horasMaximasComprovante
) {
}
