-- Trilha de ações sobre usuários (LGPD): eventos sem vínculo com protocolo, tabela append-only
CREATE TABLE log_usuario (
    id               BIGSERIAL    PRIMARY KEY,
    autor_id         BIGINT       NOT NULL,
    usuario_alvo_id  BIGINT,
    acao             VARCHAR(40)  NOT NULL,
    detalhe          TEXT,
    ip_origem        VARCHAR(45)  NOT NULL,
    timestamp        TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT fk_log_usuario_autor FOREIGN KEY (autor_id) REFERENCES usuario (id),
    CONSTRAINT fk_log_usuario_alvo FOREIGN KEY (usuario_alvo_id) REFERENCES usuario (id),
    CONSTRAINT ck_log_usuario_acao CHECK (acao IN ('SENHA_ALTERADA', 'EXTRATO_PDF_BAIXADO', 'EXTRATO_CSV_BAIXADO'))
);

CREATE INDEX idx_log_usuario_alvo_data ON log_usuario (usuario_alvo_id, timestamp DESC);
CREATE INDEX idx_log_usuario_autor_data ON log_usuario (autor_id, timestamp DESC);
