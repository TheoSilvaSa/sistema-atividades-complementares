package br.edu.tcc.atividades.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.edu.tcc.atividades.domain.entity.LogAuditoria;

public interface LogAuditoriaRepository extends JpaRepository<LogAuditoria, Long> {

    List<LogAuditoria> findByProtocoloIdOrderByTimestampDesc(Long protocoloId);
}
