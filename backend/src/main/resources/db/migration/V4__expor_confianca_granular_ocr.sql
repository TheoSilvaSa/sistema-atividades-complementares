ALTER TABLE documento DROP COLUMN instituicao_emissora;

ALTER TABLE documento ADD COLUMN nome_aluno_detectado    VARCHAR(255);
ALTER TABLE documento ADD COLUMN confianca_nome          NUMERIC(5,2);
ALTER TABLE documento ADD COLUMN confianca_data_evento   NUMERIC(5,2);
ALTER TABLE documento ADD COLUMN confianca_carga_horaria NUMERIC(5,2);
