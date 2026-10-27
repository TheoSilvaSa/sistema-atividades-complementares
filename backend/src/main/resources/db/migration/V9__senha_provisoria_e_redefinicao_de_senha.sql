-- Etapa 4 da gestão de contas: troca obrigatória da senha provisória e redefinição de senha pela coordenação.
-- O DEFAULT FALSE preenche todos os usuários existentes e vale para INSERTs manuais que não citem a coluna.
ALTER TABLE usuario ADD COLUMN deve_trocar_senha BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE log_usuario DROP CONSTRAINT ck_log_usuario_acao;

ALTER TABLE log_usuario ADD CONSTRAINT ck_log_usuario_acao
    CHECK (acao IN ('SENHA_ALTERADA', 'EXTRATO_PDF_BAIXADO', 'EXTRATO_CSV_BAIXADO', 'ALUNO_CADASTRADO', 'SENHA_REDEFINIDA'));
