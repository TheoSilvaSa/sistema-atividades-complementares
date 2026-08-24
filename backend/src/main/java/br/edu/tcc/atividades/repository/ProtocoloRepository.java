package br.edu.tcc.atividades.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.dto.response.HorasPorCategoriaResponse;

public interface ProtocoloRepository extends JpaRepository<Protocolo, Long> {

    Page<Protocolo> findByStatus(StatusProtocolo status, Pageable pageable);

    Page<Protocolo> findByStatusAndCategoriaId(StatusProtocolo status, Long categoriaId, Pageable pageable);

    Page<Protocolo> findByStatusIn(List<StatusProtocolo> statuses, Pageable pageable);

    List<Protocolo> findByCategoriaId(Long categoriaId);

    List<Protocolo> findByAlunoIdOrderByDataEnvioDesc(Long alunoId);

    long countByStatus(StatusProtocolo status);

    @Query("select coalesce(sum(p.cargaHorariaAproveitada), 0) from Protocolo p "
        + "where p.aluno.id = :alunoId and p.categoria.id = :categoriaId and p.status = :status")
    BigDecimal somarHorasAprovadasPorCategoria(@Param("alunoId") Long alunoId,
                                                @Param("categoriaId") Long categoriaId,
                                                @Param("status") StatusProtocolo status);

    @Query("select coalesce(sum(p.cargaHorariaAproveitada), 0) from Protocolo p "
        + "where p.aluno.id = :alunoId and p.status = :status")
    BigDecimal somarHorasAprovadasPorAluno(@Param("alunoId") Long alunoId, @Param("status") StatusProtocolo status);

    @Query("select new br.edu.tcc.atividades.dto.response.HorasPorCategoriaResponse("
        + "p.categoria.nome, coalesce(sum(p.cargaHorariaAproveitada), 0), p.categoria.tetoHoras) "
        + "from Protocolo p where p.aluno.id = :alunoId and p.status = :status "
        + "group by p.categoria.id, p.categoria.nome, p.categoria.tetoHoras")
    List<HorasPorCategoriaResponse> somarHorasAprovadasPorCategoriaAgrupado(@Param("alunoId") Long alunoId,
                                                                             @Param("status") StatusProtocolo status);
}
