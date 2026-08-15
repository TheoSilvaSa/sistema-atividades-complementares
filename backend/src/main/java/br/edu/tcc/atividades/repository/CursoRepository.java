package br.edu.tcc.atividades.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import br.edu.tcc.atividades.domain.entity.Curso;

public interface CursoRepository extends JpaRepository<Curso, Long> {
}
