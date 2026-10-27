-- Etapa 3 da gestão de contas: o cadastro de aluno pela coordenação passa a ser registrado em log_usuario
ALTER TABLE log_usuario DROP CONSTRAINT ck_log_usuario_acao;

ALTER TABLE log_usuario ADD CONSTRAINT ck_log_usuario_acao
    CHECK (acao IN ('SENHA_ALTERADA', 'EXTRATO_PDF_BAIXADO', 'EXTRATO_CSV_BAIXADO', 'ALUNO_CADASTRADO'));
