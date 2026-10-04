package br.edu.tcc.atividades.dto.response;

import java.time.Instant;

import br.edu.tcc.atividades.domain.enums.TipoNotificacao;

public record NotificacaoResponse(
    Long id,
    Long protocoloId,
    TipoNotificacao tipo,
    String titulo,
    String mensagem,
    boolean lida,
    Instant dataCriacao
) {
}
