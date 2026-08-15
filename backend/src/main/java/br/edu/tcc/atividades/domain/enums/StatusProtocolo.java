package br.edu.tcc.atividades.domain.enums;

/**
 * Máquina de estados do protocolo (RF06):
 * ENVIADO -> PROCESSANDO_OCR -> AGUARDANDO_AUDITORIA / REVISAO_NECESSARIA -> APROVADO / REJEITADO
 */
public enum StatusProtocolo {
    ENVIADO,
    PROCESSANDO_OCR,
    AGUARDANDO_AUDITORIA,
    REVISAO_NECESSARIA,
    APROVADO,
    REJEITADO
}
