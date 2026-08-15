package br.edu.tcc.atividades.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.edu.tcc.atividades.domain.entity.Documento;

public interface DocumentoRepository extends JpaRepository<Documento, Long> {

    boolean existsByHashSha256(String hashSha256);

    Optional<Documento> findByHashSha256(String hashSha256);

    Optional<Documento> findByProtocoloId(Long protocoloId);
}
