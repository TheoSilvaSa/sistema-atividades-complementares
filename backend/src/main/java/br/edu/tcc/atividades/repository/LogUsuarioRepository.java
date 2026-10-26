package br.edu.tcc.atividades.repository;

import java.util.List;

import org.springframework.data.repository.Repository;

import br.edu.tcc.atividades.domain.entity.LogUsuario;

/**
 * Sem update nem delete: a trilha é append-only.
 */
public interface LogUsuarioRepository extends Repository<LogUsuario, Long> {

    LogUsuario save(LogUsuario log);

    List<LogUsuario> findByUsuarioAlvoIdOrderByTimestampDesc(Long usuarioAlvoId);
}
