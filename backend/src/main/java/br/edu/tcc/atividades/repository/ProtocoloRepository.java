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
import br.edu.tcc.atividades.repository.projection.HorasPorCategoriaEixo;

public interface ProtocoloRepository extends JpaRepository<Protocolo, Long> {

    @Query("select p from Protocolo p join p.aluno a where p.status in :statuses "
        + "and (:categoriaId is null or p.categoria.id = :categoriaId) "
        + "and (:termoBusca is null "
        + "or lower(a.nome) like lower(concat('%', cast(:termoBusca as string), '%')) "
        + "or a.matricula like concat('%', cast(:termoBusca as string), '%'))")
    Page<Protocolo> buscarPorFiltros(@Param("statuses") List<StatusProtocolo> statuses,
                                      @Param("categoriaId") Long categoriaId,
                                      @Param("termoBusca") String termoBusca,
                                      Pageable pageable);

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

    @Query("select new br.edu.tcc.atividades.repository.projection.HorasPorCategoriaEixo("
        + "p.categoria.nome, p.categoria.eixoAcademico, coalesce(sum(p.cargaHorariaAproveitada), 0), p.categoria.tetoHoras) "
        + "from Protocolo p where p.aluno.id = :alunoId and p.status = :status "
        + "group by p.categoria.id, p.categoria.nome, p.categoria.eixoAcademico, p.categoria.tetoHoras "
        + "order by p.categoria.nome")
    List<HorasPorCategoriaEixo> somarHorasAprovadasPorCategoriaEEixo(@Param("alunoId") Long alunoId,
                                                                      @Param("status") StatusProtocolo status);

    @Query("select p from Protocolo p join fetch p.categoria left join fetch p.avaliadoPor "
        + "where p.aluno.id = :alunoId order by p.dataEnvio, p.id")
    List<Protocolo> listarParaExtrato(@Param("alunoId") Long alunoId);
}
