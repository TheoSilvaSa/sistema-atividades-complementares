package br.edu.tcc.atividades.dto.request;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * O e-mail é comparado com o banco exatamente como chega; como os e-mails são gravados em minúsculas e sem
 * espaços, ele é normalizado aqui para o login não depender de como o usuário digitou.
 */
public record LoginRequest(

    @NotBlank(message = "E-mail é obrigatório")
    @Email(message = "E-mail inválido")
    String email,

    @NotBlank(message = "Senha é obrigatória")
    String senha
) {

    public LoginRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
