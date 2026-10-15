package br.edu.tcc.atividades.repository.projection;

import java.math.BigDecimal;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;

public record ProgressoCategoriaAluno(
    Long categoriaId,
    String nome,
    EixoAcademico eixoAcademico,
    Integer tetoHoras,
    ModoCalculoCategoria modoCalculo,
    BigDecimal horasFixasPorComprovante,
    boolean ativa,
    BigDecimal horasAprovadas,
    long emAnalise
) {
}
