package br.edu.tcc.atividades.repository.projection;

/**
 * Estado da conta consultado a cada requisição autenticada pelo JwtAuthenticationFilter.
 */
public record EstadoAcessoUsuario(boolean deveTrocarSenha) {
}
