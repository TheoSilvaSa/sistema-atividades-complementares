package br.edu.tcc.atividades.dto.response;

public record TokenResponse(
    String accessToken,
    String tokenType,
    long expiresInMs,
    boolean trocaSenhaObrigatoria
) {

    public static TokenResponse bearer(String accessToken, long expiresInMs, boolean trocaSenhaObrigatoria) {
        return new TokenResponse(accessToken, "Bearer", expiresInMs, trocaSenhaObrigatoria);
    }
}
