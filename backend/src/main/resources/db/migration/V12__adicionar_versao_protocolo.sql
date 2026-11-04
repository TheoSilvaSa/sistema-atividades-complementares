-- Controle de concorrência otimista na decisão do protocolo
ALTER TABLE protocolo ADD COLUMN versao BIGINT NOT NULL DEFAULT 0;
