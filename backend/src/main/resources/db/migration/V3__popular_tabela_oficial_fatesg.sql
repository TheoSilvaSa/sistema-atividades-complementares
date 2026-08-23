-- Suporte ao cálculo completo por categoria: piso e teto do comprovante, modo de
-- cálculo (percentual ou horas fixas) e eixo acadêmico, conforme a tabela oficial
-- de Atividades Complementares da FATESG.
ALTER TABLE categoria_atividade
    ADD COLUMN modo_calculo VARCHAR(20) NOT NULL DEFAULT 'PERCENTUAL',
    ADD COLUMN eixo_academico VARCHAR(20) NOT NULL DEFAULT 'EXTENSAO',
    ADD COLUMN horas_minimas_comprovante INTEGER,
    ADD COLUMN horas_maximas_comprovante INTEGER,
    ADD COLUMN horas_fixas_por_comprovante NUMERIC(6,2);

-- Os defaults acima só existem para retrocompatibilizar as linhas já existentes
-- (que serão desativadas logo abaixo); nenhuma linha nova deve depender deles.
ALTER TABLE categoria_atividade
    ALTER COLUMN modo_calculo DROP DEFAULT,
    ALTER COLUMN eixo_academico DROP DEFAULT,
    ALTER COLUMN percentual_aproveitamento DROP NOT NULL;

ALTER TABLE categoria_atividade
    ADD CONSTRAINT chk_categoria_modo_calculo CHECK (
        (modo_calculo = 'PERCENTUAL' AND percentual_aproveitamento IS NOT NULL AND horas_fixas_por_comprovante IS NULL)
        OR
        (modo_calculo = 'HORAS_FIXAS' AND horas_fixas_por_comprovante IS NOT NULL AND percentual_aproveitamento IS NULL)
    );

-- Desativa (soft delete) as categorias-semente de exemplo criadas nas etapas
-- anteriores: a tabela oficial da FATESG abaixo passa a ser o conjunto vigente.
UPDATE categoria_atividade SET ativa = false;

-- EIXO: ENSINO
INSERT INTO categoria_atividade
    (nome, teto_horas, eixo_academico, modo_calculo, percentual_aproveitamento, horas_fixas_por_comprovante, horas_minimas_comprovante, horas_maximas_comprovante, ativa)
VALUES
    ('Participação em seminários/simpósios em outras instituições', 100, 'ENSINO', 'HORAS_FIXAS', NULL, 1, 1, 1, true),
    ('Participação em seminários/simpósios na Fatesg', 100, 'ENSINO', 'HORAS_FIXAS', NULL, 2, 2, 4, true),
    ('Acessibilidade e Inclusão (Libras/Braille/Diversidade)', 20, 'ENSINO', 'HORAS_FIXAS', NULL, 20, 30, 100, true),
    ('Monitoria Acadêmica', 30, 'ENSINO', 'HORAS_FIXAS', NULL, 30, 30, 30, true),
    ('Visita Técnica', 20, 'ENSINO', 'HORAS_FIXAS', NULL, 2, 2, 4, true),
    ('Visita em Feiras', 20, 'ENSINO', 'HORAS_FIXAS', NULL, 4, 4, 24, true),
    ('Ministrante de Curso', 20, 'ENSINO', 'HORAS_FIXAS', NULL, 20, 20, 100, true);

-- EIXO: PESQUISA
INSERT INTO categoria_atividade
    (nome, teto_horas, eixo_academico, modo_calculo, percentual_aproveitamento, horas_fixas_por_comprovante, horas_minimas_comprovante, horas_maximas_comprovante, ativa)
VALUES
    ('Participação em Projeto de Pesquisa / Iniciação Científica', 30, 'PESQUISA', 'HORAS_FIXAS', NULL, 30, 30, 30, true),
    ('Apresentação oral em eventos técnicos/SENAI', 20, 'PESQUISA', 'HORAS_FIXAS', NULL, 2, 4, 12, true),
    ('Publicação de artigo técnico-científico completo', 40, 'PESQUISA', 'HORAS_FIXAS', NULL, 20, NULL, NULL, true),
    ('Publicação de resumo técnico-científico', 20, 'PESQUISA', 'HORAS_FIXAS', NULL, 10, NULL, NULL, true),
    ('Autoria/Coautoria em capítulo de livro', 40, 'PESQUISA', 'HORAS_FIXAS', NULL, 20, NULL, NULL, true);

-- EIXO: EXTENSÃO
INSERT INTO categoria_atividade
    (nome, teto_horas, eixo_academico, modo_calculo, percentual_aproveitamento, horas_fixas_por_comprovante, horas_minimas_comprovante, horas_maximas_comprovante, ativa)
VALUES
    ('Participação e organização de eventos', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 4, 4, 12, true),
    ('Participação em Congressos na Fatesg', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 4, 4, 12, true),
    ('Participação em Congressos em outras instituições', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 2, 4, 12, true),
    ('Cursos/Minicursos em outras instituições', 40, 'EXTENSAO', 'PERCENTUAL', 10.00, NULL, 10, 100, true),
    ('Cursos/Minicursos no SENAI / Fatesg', 40, 'EXTENSAO', 'PERCENTUAL', 25.00, NULL, 10, 200, true),
    ('Participação em pré-incubadora e startups', 40, 'EXTENSAO', 'HORAS_FIXAS', NULL, 20, NULL, NULL, true),
    ('Representação acadêmica / colegiado / turma', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 5, NULL, NULL, true),
    ('Trabalho voluntário e doação de sangue', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 5, NULL, NULL, true),
    ('Curso de língua estrangeira', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 10, 40, 100, true),
    ('Ouvinte em bancas de TCC / Projeto Integrador', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 2, NULL, NULL, true),
    ('Premiação em eventos realizados na Fatesg', 20, 'EXTENSAO', 'HORAS_FIXAS', NULL, 10, NULL, NULL, true);
