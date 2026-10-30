package br.edu.tcc.atividades.dto.response;

public record StatusContaResponse(
    Long id,
    String nome,
    String email,
    String matricula,
    boolean ativo
) {
}
