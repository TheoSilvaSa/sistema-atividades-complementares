package br.edu.tcc.atividades.dto.response;

/**
 * Leva a nova senha provisória em texto puro, exibida uma única vez. O toString a omite para ela não chegar a logs.
 */
public record SenhaRedefinidaResponse(
    Long id,
    String nome,
    String email,
    String matricula,
    String senhaProvisoria
) {

    @Override
    public String toString() {
        return "SenhaRedefinidaResponse[id=" + id + ", nome=" + nome + ", email=" + email + ", matricula=" + matricula
            + ", senhaProvisoria=***]";
    }
}
