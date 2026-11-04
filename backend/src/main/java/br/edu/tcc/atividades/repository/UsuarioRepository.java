package br.edu.tcc.atividades.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.dto.response.AlunoResumoResponse;
import br.edu.tcc.atividades.repository.projection.EstadoAcessoUsuario;
import br.edu.tcc.atividades.repository.projection.QuantidadePorFaixa;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    String HORAS_APROVADAS = "(select coalesce(sum(p.cargaHorariaAproveitada), 0) from Protocolo p "
        + "where p.aluno = u and p.status = br.edu.tcc.atividades.domain.enums.StatusProtocolo.APROVADO)";

    String CONDICAO_APTO = "(c.cargaHorariaComplementarExigida > 0 and " + HORAS_APROVADAS
        + " >= c.cargaHorariaComplementarExigida)";

    String CONDICAO_PENDENTE = "(c.id is null or c.cargaHorariaComplementarExigida <= 0 or " + HORAS_APROVADAS
        + " < c.cargaHorariaComplementarExigida)";

    String FILTROS_LISTAGEM_ALUNOS = "from Usuario u left join u.curso c "
        + "where u.role = br.edu.tcc.atividades.domain.enums.Role.ROLE_ALUNO "
        + "and (:termoBusca is null "
        + "or lower(u.nome) like lower(concat('%', cast(:termoBusca as string), '%')) "
        + "or u.matricula like concat('%', cast(:termoBusca as string), '%')) "
        + "and (:apto is null or (:apto = true and " + CONDICAO_APTO + ") "
        + "or (:apto = false and " + CONDICAO_PENDENTE + "))";

    Optional<Usuario> findByEmail(String email);

    @Query("select new br.edu.tcc.atividades.repository.projection.EstadoAcessoUsuario("
        + "u.ativo, u.deveTrocarSenha, u.sessoesInvalidadasEm) from Usuario u where u.email = :email")
    Optional<EstadoAcessoUsuario> buscarEstadoAcesso(@Param("email") String email);

    /** Devolve 1 só para quem mudou o estado: conta já inativa (ou de coordenador) não é tocada. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Usuario u set u.ativo = false, u.sessoesInvalidadasEm = :instante "
        + "where u.id = :id and u.role = br.edu.tcc.atividades.domain.enums.Role.ROLE_ALUNO and u.ativo = true")
    int inativarAluno(@Param("id") Long id, @Param("instante") Instant instante);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Usuario u set u.ativo = true "
        + "where u.id = :id and u.role = br.edu.tcc.atividades.domain.enums.Role.ROLE_ALUNO and u.ativo = false")
    int reativarAluno(@Param("id") Long id);

    /**
     * Serializa as aprovações do mesmo aluno até o commit. FOR NO KEY UPDATE não conflita com o FOR KEY SHARE da
     * verificação de chave estrangeira: envio de certificado, notificação e logs do aluno não ficam esperando, e a
     * rejeição concorrente não forma deadlock com a aprovação. Com FOR UPDATE, os dois problemas apareceriam.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = "select id from usuario where id = :id for no key update", nativeQuery = true)
    Long travarParaDecisao(@Param("id") Long id);

    /** Vale até o fim da transação (o terceiro argumento). O hint de timeout do JPA é ignorado no PostgreSQL. */
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = "select set_config('lock_timeout', '5000ms', true)", nativeQuery = true)
    String limitarEsperaDeLock();

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByMatriculaIgnoreCase(String matricula);

    @Query(value = "select faixa, count(*) as quantidade from ("
        + "select case "
        + "when c.id is null or c.carga_horaria_complementar_exigida <= 0 then 'SEM_CARGA_DEFINIDA' "
        + "when h.horas >= c.carga_horaria_complementar_exigida then 'CONCLUIDO' "
        + "when h.horas * 100 < c.carga_horaria_complementar_exigida * 25 then 'DE_0_A_25' "
        + "when h.horas * 100 < c.carga_horaria_complementar_exigida * 50 then 'DE_25_A_50' "
        + "when h.horas * 100 < c.carga_horaria_complementar_exigida * 75 then 'DE_50_A_75' "
        + "else 'DE_75_A_100' end as faixa "
        + "from usuario u "
        + "left join curso c on c.id = u.curso_id "
        + "cross join lateral (select floor(coalesce(sum(p.carga_horaria_aproveitada), 0)) as horas from protocolo p "
        + "where p.aluno_id = u.id and p.status = 'APROVADO') h "
        + "where u.role = 'ROLE_ALUNO') alunos "
        + "group by faixa", nativeQuery = true)
    List<QuantidadePorFaixa> contarAlunosPorFaixaDeProgresso();

    @Query("select u from Usuario u left join fetch u.curso "
        + "where u.id = :id and u.role = br.edu.tcc.atividades.domain.enums.Role.ROLE_ALUNO")
    Optional<Usuario> findAlunoComCursoById(@Param("id") Long id);

    @Query(value = "select new br.edu.tcc.atividades.dto.response.AlunoResumoResponse("
        + "u.id, u.nome, u.matricula, c.nome, c.cargaHorariaComplementarExigida, " + HORAS_APROVADAS + ", u.ativo) "
        + FILTROS_LISTAGEM_ALUNOS + " order by lower(u.nome), u.id",
        countQuery = "select count(u) " + FILTROS_LISTAGEM_ALUNOS)
    Page<AlunoResumoResponse> listarAlunosComHorasAprovadas(@Param("termoBusca") String termoBusca,
                                                             @Param("apto") Boolean apto,
                                                             Pageable pageable);
}
