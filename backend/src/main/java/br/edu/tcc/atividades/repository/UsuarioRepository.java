package br.edu.tcc.atividades.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.dto.response.AlunoResumoResponse;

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

    boolean existsByEmail(String email);

    long countByRole(Role role);

    @Query("select count(u) from Usuario u left join u.curso c "
        + "where u.role = br.edu.tcc.atividades.domain.enums.Role.ROLE_ALUNO and " + CONDICAO_APTO)
    long contarAlunosAptos();

    @Query("select u from Usuario u left join fetch u.curso "
        + "where u.id = :id and u.role = br.edu.tcc.atividades.domain.enums.Role.ROLE_ALUNO")
    Optional<Usuario> findAlunoComCursoById(@Param("id") Long id);

    @Query(value = "select new br.edu.tcc.atividades.dto.response.AlunoResumoResponse("
        + "u.id, u.nome, u.matricula, c.nome, c.cargaHorariaComplementarExigida, " + HORAS_APROVADAS + ") "
        + FILTROS_LISTAGEM_ALUNOS + " order by lower(u.nome), u.id",
        countQuery = "select count(u) " + FILTROS_LISTAGEM_ALUNOS)
    Page<AlunoResumoResponse> listarAlunosComHorasAprovadas(@Param("termoBusca") String termoBusca,
                                                             @Param("apto") Boolean apto,
                                                             Pageable pageable);
}
