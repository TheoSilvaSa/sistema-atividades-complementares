package br.edu.tcc.atividades.dto.response;

public record CursoResponse(
    Long id,
    String nome,
    Integer cargaHorariaComplementarExigida
) {
}
