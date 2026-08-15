package br.edu.tcc.atividades.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;

public interface CategoriaAtividadeRepository extends JpaRepository<CategoriaAtividade, Long> {

    List<CategoriaAtividade> findByAtivaTrue();

    boolean existsByNome(String nome);
}
