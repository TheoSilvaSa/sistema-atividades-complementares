-- Notificações na plataforma (RF14): avisos ao aluno sobre mudanças de status do protocolo
CREATE TABLE notificacao (
    id             BIGSERIAL PRIMARY KEY,
    usuario_id     BIGINT       NOT NULL,
    protocolo_id   BIGINT       NOT NULL,
    tipo           VARCHAR(30)  NOT NULL,
    titulo         VARCHAR(150) NOT NULL,
    mensagem       TEXT         NOT NULL,
    lida           BOOLEAN      NOT NULL DEFAULT FALSE,
    data_criacao   TIMESTAMP    NOT NULL DEFAULT now(),
    data_leitura   TIMESTAMP,
    CONSTRAINT fk_notificacao_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_notificacao_protocolo FOREIGN KEY (protocolo_id) REFERENCES protocolo (id),
    CONSTRAINT uk_notificacao_protocolo_tipo UNIQUE (protocolo_id, tipo),
    CONSTRAINT ck_notificacao_tipo CHECK (tipo IN ('REVISAO_NECESSARIA', 'APROVADO', 'REJEITADO')),
    CONSTRAINT ck_notificacao_leitura CHECK (lida = (data_leitura IS NOT NULL))
);

CREATE INDEX idx_notificacao_usuario_data ON notificacao (usuario_id, data_criacao DESC);
CREATE INDEX idx_notificacao_usuario_nao_lida ON notificacao (usuario_id) WHERE lida = FALSE;
