package br.edu.tcc.atividades.service;

public record DocumentoDecididoEvent(
    Long documentoId,
    String keyOrigem,
    Long alunoId,
    Long protocoloId,
    String hashSha256,
    String extensao
) {
}
