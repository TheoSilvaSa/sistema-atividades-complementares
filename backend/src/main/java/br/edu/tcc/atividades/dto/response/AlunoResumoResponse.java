package br.edu.tcc.atividades.dto.response;

import java.math.BigDecimal;
import java.math.RoundingMode;

import br.edu.tcc.atividades.domain.enums.SituacaoAluno;

public record AlunoResumoResponse(
    Long id,
    String nome,
    String matricula,
    String cursoNome,
    Integer cargaHorariaExigida,
    BigDecimal horasAprovadas,
    SituacaoAluno situacao,
    boolean ativo
) {

    public AlunoResumoResponse(Long id, String nome, String matricula, String cursoNome,
                               Integer cargaHorariaExigida, BigDecimal horasAprovadas, boolean ativo) {
        this(id, nome, matricula, cursoNome, cargaHorariaExigida,
            horasAprovadas.setScale(0, RoundingMode.FLOOR),
            SituacaoAluno.de(cargaHorariaExigida, horasAprovadas), ativo);
    }
}
