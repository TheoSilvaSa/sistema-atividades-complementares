package br.edu.tcc.atividades.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.repository.projection.ProgressoCategoriaAluno;

public interface CategoriaAtividadeRepository extends JpaRepository<CategoriaAtividade, Long> {

    String HORAS_APROVADAS_ALUNO = "coalesce(sum(case when p.status = "
        + "br.edu.tcc.atividades.domain.enums.StatusProtocolo.APROVADO then p.cargaHorariaAproveitada end), 0)";

    String CERTIFICADOS_EM_ANALISE_ALUNO = "count(case when p.status in ("
        + "br.edu.tcc.atividades.domain.enums.StatusProtocolo.ENVIADO, "
        + "br.edu.tcc.atividades.domain.enums.StatusProtocolo.PROCESSANDO_OCR, "
        + "br.edu.tcc.atividades.domain.enums.StatusProtocolo.AGUARDANDO_AUDITORIA, "
        + "br.edu.tcc.atividades.domain.enums.StatusProtocolo.REVISAO_NECESSARIA) then 1 end)";

    List<CategoriaAtividade> findByAtivaTrue();

    boolean existsByNome(String nome);

    @Query("select new br.edu.tcc.atividades.repository.projection.ProgressoCategoriaAluno("
        + "c.id, c.nome, c.eixoAcademico, c.tetoHoras, c.modoCalculo, c.horasFixasPorComprovante, c.ativa, "
        + HORAS_APROVADAS_ALUNO + ", " + CERTIFICADOS_EM_ANALISE_ALUNO + ") "
        + "from CategoriaAtividade c left join Protocolo p on p.categoria = c and p.aluno.id = :alunoId "
        + "group by c.id, c.nome, c.eixoAcademico, c.tetoHoras, c.modoCalculo, c.horasFixasPorComprovante, c.ativa "
        + "having c.ativa = true or " + HORAS_APROVADAS_ALUNO + " > 0 or " + CERTIFICADOS_EM_ANALISE_ALUNO + " > 0 "
        + "order by c.nome")
    List<ProgressoCategoriaAluno> listarProgressoDoAluno(@Param("alunoId") Long alunoId);
}
