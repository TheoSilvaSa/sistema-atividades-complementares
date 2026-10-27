package br.edu.tcc.atividades.dto.response;

public record TokenResponse(
    String accessToken,
    String tokenType,
    long expiresInMs,
    boolean trocaSenhaObrigatoria
) {
}
