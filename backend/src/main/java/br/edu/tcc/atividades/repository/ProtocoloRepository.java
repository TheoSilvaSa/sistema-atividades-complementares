package br.edu.tcc.atividades.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.edu.tcc.atividades.domain.entity.Protocolo;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;
import br.edu.tcc.atividades.repository.projection.HorasAprovadasPorCategoria;
import br.edu.tcc.atividades.repository.projection.HorasPorCategoriaEixo;
import br.edu.tcc.atividades.repository.projection.QuantidadePorMotivo;
import br.edu.tcc.atividades.repository.projection.QuantidadePorStatus;

public interface ProtocoloRepository extends JpaRepository<Protocolo, Long>, ProtocoloRepositoryCustom {

    String FILTROS_TRIAGEM = "from Protocolo p join p.aluno a where p.status in :statuses "
        + "and (:categoriaId is null or p.categoria.id = :categoriaId) "
        + "and (:termoBusca is null "
        + "or lower(a.nome) like lower(concat('%', cast(:termoBusca as string), '%')) "
        + "or a.matricula like concat('%', cast(:termoBusca as string), '%'))";

    @EntityGraph(attributePaths = {"aluno", "categoria", "avaliadoPor"})
    @Query(value = "select p " + FILTROS_TRIAGEM, countQuery = "select count(p) " + FILTROS_TRIAGEM)
    Page<Protocolo> buscarPorFiltros(@Param("statuses") List<StatusProtocolo> statuses,
                                      @Param("categoriaId") Long categoriaId,
                                      @Param("termoBusca") String termoBusca,
                                      Pageable pageable);

    List<Protocolo> findByCategoriaId(Long categoriaId);

    @EntityGraph(attributePaths = "categoria")
    List<Protocolo> findByAlunoIdOrderByDataEnvioDesc(Long alunoId);

    @Query("select coalesce(sum(p.cargaHorariaAproveitada), 0) from Protocolo p "
        + "where p.aluno.id = :alunoId and p.categoria.id = :categoriaId and p.status = :status")
    BigDecimal somarHorasAprovadasPorCategoria(@Param("alunoId") Long alunoId,
                                                @Param("categoriaId") Long categoriaId,
                                                @Param("status") StatusProtocolo status);

    @Query("select coalesce(sum(p.cargaHorariaAproveitada), 0) from Protocolo p "
        + "where p.aluno.id = :alunoId and p.status = :status")
    BigDecimal somarHorasAprovadasPorAluno(@Param("alunoId") Long alunoId, @Param("status") StatusProtocolo status);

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

    @Query("select new br.edu.tcc.atividades.repository.projection.QuantidadePorStatus(p.status, count(p)) "
        + "from Protocolo p group by p.status")
    List<QuantidadePorStatus> contarPorStatus();

    @Query("select new br.edu.tcc.atividades.repository.projection.QuantidadePorMotivo(p.motivoRevisao, count(p)) "
        + "from Protocolo p group by p.motivoRevisao")
    List<QuantidadePorMotivo> contarPorMotivoRevisao();

    @Query("select new br.edu.tcc.atividades.repository.projection.HorasAprovadasPorCategoria("
        + "c.id, c.nome, c.ativa, sum(p.cargaHorariaAproveitada)) "
        + "from Protocolo p join p.categoria c "
        + "where p.status = br.edu.tcc.atividades.domain.enums.StatusProtocolo.APROVADO "
        + "group by c.id, c.nome, c.ativa "
        + "having sum(p.cargaHorariaAproveitada) > 0 "
        + "order by sum(p.cargaHorariaAproveitada) desc, c.nome")
    List<HorasAprovadasPorCategoria> listarCategoriasComMaisHorasAprovadas(Limit limite);
}
