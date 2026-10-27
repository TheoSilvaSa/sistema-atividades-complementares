package br.edu.tcc.atividades.security;

/**
 * Bloqueio de quem está com a senha provisória: o JwtAuthenticationFilter autentica esse usuário só com a
 * AUTORIDADE, sem a role, e o SecurityConfig libera para ela apenas a troca da própria senha.
 */
public final class TrocaSenhaObrigatoria {

    public static final String AUTORIDADE = "TROCA_SENHA_PENDENTE";
    public static final String CODIGO = "TROCA_SENHA_OBRIGATORIA";
    public static final String ROTA_TROCA_SENHA = "/api/usuarios/me/senha";

    private TrocaSenhaObrigatoria() {
    }
}
