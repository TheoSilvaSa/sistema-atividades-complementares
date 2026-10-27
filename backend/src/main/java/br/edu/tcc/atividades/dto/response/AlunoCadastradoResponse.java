package br.edu.tcc.atividades.dto.response;

/**
 * Única resposta que leva a senha provisória em texto puro. O toString a omite para ela não chegar a logs.
 */
public record AlunoCadastradoResponse(
    Long id,
    String nome,
    String email,
    String matricula,
    Long cursoId,
    String cursoNome,
    String senhaProvisoria
) {

    @Override
    public String toString() {
        return "AlunoCadastradoResponse[id=" + id + ", nome=" + nome + ", email=" + email + ", matricula=" + matricula
            + ", cursoId=" + cursoId + ", cursoNome=" + cursoNome + ", senhaProvisoria=***]";
    }
}
