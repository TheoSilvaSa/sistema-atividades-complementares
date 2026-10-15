package br.edu.tcc.atividades.dto.response;

public record EnviosPorMesResponse(
    int ano,
    int mes,
    long quantidade
) {
}
