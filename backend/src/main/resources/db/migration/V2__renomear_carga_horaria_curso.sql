-- Corrige a semântica do campo: não é a carga horária total da graduação,
-- e sim a carga horária de Atividades Complementares exigida para colação de grau.
ALTER TABLE curso RENAME COLUMN carga_horaria_total_curricular TO carga_horaria_complementar_exigida;

UPDATE curso SET carga_horaria_complementar_exigida = 100;
