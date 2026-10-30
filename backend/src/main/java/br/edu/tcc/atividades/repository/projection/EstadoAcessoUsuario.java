package br.edu.tcc.atividades.repository.projection;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Estado da conta consultado a cada requisição autenticada pelo JwtAuthenticationFilter.
 */
public record EstadoAcessoUsuario(boolean ativo, boolean deveTrocarSenha, Instant sessoesInvalidadasEm) {

    /**
     * O iat do JWT tem precisão de segundos: o instante gravado é truncado para o token emitido no mesmo segundo
     * da troca (o token novo) continuar valendo. Token sem iat é recusado quando há sessões invalidadas.
     */
    public boolean sessaoInvalidada(Instant emitidoEm) {
        if (sessoesInvalidadasEm == null) {
            return false;
        }
        return emitidoEm == null || emitidoEm.isBefore(sessoesInvalidadasEm.truncatedTo(ChronoUnit.SECONDS));
    }
}
