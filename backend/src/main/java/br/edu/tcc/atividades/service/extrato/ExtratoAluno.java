package br.edu.tcc.atividades.service.extrato;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.SituacaoAluno;
import br.edu.tcc.atividades.domain.enums.StatusProtocolo;

public record ExtratoAluno(
    String nome,
    String matricula,
    String cursoNome,
    Integer cargaHorariaExigida,
    BigDecimal horasAprovadas,
    BigDecimal saldo,
    BigDecimal percentualConcluido,
    SituacaoAluno situacao,
    List<HorasEixo> horasPorEixo,
    List<HorasCategoria> horasPorCategoria,
    List<Certificado> certificados,
    LocalDateTime emitidoEm
) {

    public record HorasEixo(EixoAcademico eixo, BigDecimal horas) {
    }

    public record HorasCategoria(String categoriaNome, EixoAcademico eixo, BigDecimal horas, Integer tetoHoras) {
    }

    public record Certificado(
        LocalDateTime dataEnvio,
        String categoriaNome,
        EixoAcademico eixo,
        StatusProtocolo status,
        BigDecimal horasAproveitadas,
        String avaliadorNome,
        String justificativa
    ) {
    }
}
