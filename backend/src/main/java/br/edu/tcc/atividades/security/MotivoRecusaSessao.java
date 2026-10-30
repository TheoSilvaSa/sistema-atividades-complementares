package br.edu.tcc.atividades.security;

/**
 * Motivo pelo qual o JwtAuthenticationFilter deixou de autenticar um token válido. O filtro grava o motivo no
 * ATRIBUTO da requisição e o ProblemDetailAuthenticationEntryPoint responde 401 com o "codigo" correspondente.
 */
public enum MotivoRecusaSessao {

    CONTA_INATIVA("Sua conta foi desativada. Procure a coordenação."),
    SESSAO_EXPIRADA("Sua sessão foi encerrada porque a senha foi alterada. Faça login novamente.");

    public static final String ATRIBUTO = MotivoRecusaSessao.class.getName();

    private final String detalhe;

    MotivoRecusaSessao(String detalhe) {
        this.detalhe = detalhe;
    }

    public String detalhe() {
        return detalhe;
    }
}
