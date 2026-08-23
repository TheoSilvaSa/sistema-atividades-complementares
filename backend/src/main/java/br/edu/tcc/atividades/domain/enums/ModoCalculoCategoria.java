package br.edu.tcc.atividades.domain.enums;

/**
 * Como o motor de regras converte a carga horária lida do comprovante em horas aproveitáveis:
 * PERCENTUAL aplica categoria.percentualAproveitamento sobre a carga elegível;
 * HORAS_FIXAS atribui sempre categoria.horasFixasPorComprovante, independente da carga elegível.
 */
public enum ModoCalculoCategoria {
    PERCENTUAL,
    HORAS_FIXAS
}
