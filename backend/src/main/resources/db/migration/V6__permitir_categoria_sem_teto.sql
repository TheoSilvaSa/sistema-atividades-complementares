-- Categoria sem limite de horas (regulamento FATESG, Anexo A: "Sem restrição").
-- teto_horas NULL = sem teto na categoria; o limite da carga complementar do curso continua valendo.
ALTER TABLE categoria_atividade
    ALTER COLUMN teto_horas DROP NOT NULL;

ALTER TABLE categoria_atividade
    ADD CONSTRAINT chk_categoria_teto_positivo CHECK (teto_horas IS NULL OR teto_horas > 0);

-- Os dois seminários foram carregados pela V3 com teto 100 como substituto de "Sem restrição".
-- Monitoria e Projeto de Pesquisa (limite "1" = um comprovante de 30h) continuam com teto 30.
-- A migração falha se o UPDATE não atingir exatamente as 2 categorias, evitando um ajuste parcial silencioso.
DO $$
DECLARE
    linhas_afetadas INTEGER;
BEGIN
    UPDATE categoria_atividade
       SET teto_horas = NULL
     WHERE nome IN ('Participação em seminários/simpósios em outras instituições',
                    'Participação em seminários/simpósios na Fatesg');

    GET DIAGNOSTICS linhas_afetadas = ROW_COUNT;

    IF linhas_afetadas <> 2 THEN
        RAISE EXCEPTION 'V6: esperadas 2 categorias de seminários, encontradas %', linhas_afetadas;
    END IF;
END $$;
