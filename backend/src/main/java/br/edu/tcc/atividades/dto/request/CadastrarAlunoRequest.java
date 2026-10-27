package br.edu.tcc.atividades.dto.request;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Normaliza os campos no construtor, antes da Bean Validation: os tamanhos valem para o valor sem espaços nas
 * pontas, e o e-mail é gravado em minúsculas, como o login o compara.
 */
public record CadastrarAlunoRequest(

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 150, message = "Nome deve ter no máximo 150 caracteres")
    String nome,

    @NotBlank(message = "E-mail é obrigatório")
    @Email(message = "E-mail inválido")
    @Size(max = 180, message = "E-mail deve ter no máximo 180 caracteres")
    String email,

    @NotBlank(message = "Matrícula é obrigatória")
    @Size(max = 30, message = "Matrícula deve ter no máximo 30 caracteres")
    @Pattern(regexp = "^[A-Za-z0-9./-]*$", message = "Matrícula deve conter apenas letras, números, ponto, hífen ou barra")
    String matricula,

    @NotNull(message = "Curso é obrigatório")
    Long cursoId
) {

    public CadastrarAlunoRequest {
        nome = nome == null ? null : nome.trim();
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        matricula = matricula == null ? null : matricula.trim();
    }
}
