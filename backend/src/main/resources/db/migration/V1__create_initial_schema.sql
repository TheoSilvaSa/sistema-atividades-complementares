-- Curso
CREATE TABLE curso (
    id                              BIGSERIAL PRIMARY KEY,
    nome                            VARCHAR(150) NOT NULL,
    carga_horaria_total_curricular  INTEGER NOT NULL
);

-- Categoria de atividade complementar (soft delete via campo 'ativa')
CREATE TABLE categoria_atividade (
    id                          BIGSERIAL PRIMARY KEY,
    nome                        VARCHAR(150) NOT NULL,
    teto_horas                  INTEGER NOT NULL,
    percentual_aproveitamento   NUMERIC(5,2) NOT NULL,
    ativa                       BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_categoria_atividade_nome UNIQUE (nome)
);

-- Usuario (ROLE_ALUNO / ROLE_COORDENADOR)
CREATE TABLE usuario (
    id          BIGSERIAL PRIMARY KEY,
    nome        VARCHAR(150) NOT NULL,
    email       VARCHAR(180) NOT NULL,
    senha_hash  VARCHAR(255) NOT NULL,
    role        VARCHAR(20) NOT NULL,
    matricula   VARCHAR(30),
    curso_id    BIGINT,
    criado_em   TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT uk_usuario_email UNIQUE (email),
    CONSTRAINT uk_usuario_matricula UNIQUE (matricula),
    CONSTRAINT fk_usuario_curso FOREIGN KEY (curso_id) REFERENCES curso (id)
);

-- Protocolo: máquina de estados (RF06) + resultado do motor de regras (RF05/RF08)
CREATE TABLE protocolo (
    id                          BIGSERIAL PRIMARY KEY,
    aluno_id                    BIGINT NOT NULL,
    categoria_id                BIGINT NOT NULL,
    avaliado_por_id             BIGINT,
    status                      VARCHAR(30) NOT NULL DEFAULT 'ENVIADO',
    motivo_revisao              VARCHAR(40),
    carga_horaria_declarada     INTEGER,
    carga_horaria_aproveitada   NUMERIC(7,2),
    justificativa_decisao       TEXT,
    data_envio                  TIMESTAMP NOT NULL DEFAULT now(),
    data_atualizacao            TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT fk_protocolo_aluno FOREIGN KEY (aluno_id) REFERENCES usuario (id),
    CONSTRAINT fk_protocolo_categoria FOREIGN KEY (categoria_id) REFERENCES categoria_atividade (id),
    CONSTRAINT fk_protocolo_avaliado_por FOREIGN KEY (avaliado_por_id) REFERENCES usuario (id)
);

CREATE INDEX idx_protocolo_status ON protocolo (status);
CREATE INDEX idx_protocolo_aluno ON protocolo (aluno_id);

-- Documento: arquivo físico no S3 + metadados extraídos via Textract
CREATE TABLE documento (
    id                        BIGSERIAL PRIMARY KEY,
    protocolo_id              BIGINT NOT NULL,
    path                      VARCHAR(500) NOT NULL,
    nome_arquivo_original     VARCHAR(255) NOT NULL,
    content_type              VARCHAR(100) NOT NULL,
    tamanho_bytes             BIGINT NOT NULL,
    hash_sha256               VARCHAR(64) NOT NULL,
    instituicao_emissora      VARCHAR(255),
    data_evento               DATE,
    carga_horaria_documento   INTEGER,
    confianca_ocr             NUMERIC(5,2),
    criado_em                 TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT uk_documento_hash_sha256 UNIQUE (hash_sha256),
    CONSTRAINT fk_documento_protocolo FOREIGN KEY (protocolo_id) REFERENCES protocolo (id)
);

CREATE INDEX idx_documento_protocolo ON documento (protocolo_id);

-- Log de auditoria (RF12): tabela append-only
CREATE TABLE log_auditoria (
    id               BIGSERIAL PRIMARY KEY,
    usuario_id       BIGINT NOT NULL,
    protocolo_id     BIGINT NOT NULL,
    acao_realizada   VARCHAR(20) NOT NULL,
    justificativa    TEXT,
    ip_origem        VARCHAR(45) NOT NULL,
    timestamp        TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT fk_log_auditoria_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT fk_log_auditoria_protocolo FOREIGN KEY (protocolo_id) REFERENCES protocolo (id)
);

CREATE INDEX idx_log_auditoria_protocolo ON log_auditoria (protocolo_id);
