package br.edu.tcc.atividades.repository;

import java.time.Instant;
import java.util.List;

public interface ProtocoloRepositoryCustom {

    /**
     * Conta os protocolos enviados em cada intervalo [limites[i], limites[i + 1]) numa única consulta.
     * Os limites vão como parâmetro, convertidos pelo Hibernate do mesmo jeito que data_envio é gravada.
     */
    List<Long> contarEnviosPorPeriodo(List<Instant> limites);
}
