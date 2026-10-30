-- Etapa 5B da gestão de contas: ativação/inativação de contas de aluno pela coordenação.
-- O DEFAULT TRUE deixa todos os usuários existentes ativos e vale para INSERTs manuais que não citem a coluna.
ALTER TABLE usuario ADD COLUMN ativo BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE log_usuario DROP CONSTRAINT ck_log_usuario_acao;

ALTER TABLE log_usuario ADD CONSTRAINT ck_log_usuario_acao
    CHECK (acao IN ('SENHA_ALTERADA', 'EXTRATO_PDF_BAIXADO', 'EXTRATO_CSV_BAIXADO', 'ALUNO_CADASTRADO',
                    'SENHA_REDEFINIDA', 'CONTA_INATIVADA', 'CONTA_REATIVADA'));
