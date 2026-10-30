package br.edu.tcc.atividades.domain.enums;

/**
 * Ações registradas em log_usuario. Novo valor exige atualizar o CHECK ck_log_usuario_acao numa migração.
 */
public enum AcaoUsuario {
    SENHA_ALTERADA,
    EXTRATO_PDF_BAIXADO,
    EXTRATO_CSV_BAIXADO,
    ALUNO_CADASTRADO,
    SENHA_REDEFINIDA,
    CONTA_INATIVADA,
    CONTA_REATIVADA
}
