package br.edu.tcc.atividades.service.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;

/**
 * Implementa a cascata de cálculo por categoria da tabela oficial de Atividades
 * Complementares da FATESG:
 * 1. Piso: carga lida abaixo de categoria.horasMinimasComprovante -> 0h, sem seguir adiante.
 * 2. Teto do comprovante: a carga elegível é limitada a categoria.horasMaximasComprovante.
 * 3. Cálculo: percentual sobre a carga elegível, ou o valor fixo da categoria.
 * 4. Teto da categoria: limitado ao saldo restante (teto - acumulado); categoria sem teto pula este passo.
 */
@Component
public class RegraPadraoAproveitamentoStrategy implements RegraAproveitamentoStrategy {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    @Override
    public ResultadoCalculoCategoria calcular(ContextoCalculoAproveitamento contexto) {
        CategoriaAtividade categoria = contexto.categoria();
        Integer cargaHorariaLida = contexto.cargaHorariaLida();

        Integer horasMinimas = categoria.getHorasMinimasComprovante();
        if (cargaHorariaLida == null || (horasMinimas != null && cargaHorariaLida < horasMinimas)) {
            return ResultadoCalculoCategoria.resultadoAbaixoDoPiso();
        }

        Integer horasMaximas = categoria.getHorasMaximasComprovante();
        BigDecimal cargaElegivel = horasMaximas != null
            ? BigDecimal.valueOf(Math.min(cargaHorariaLida, horasMaximas))
            : BigDecimal.valueOf(cargaHorariaLida);

        BigDecimal horasCalculadas = categoria.getModoCalculo() == ModoCalculoCategoria.HORAS_FIXAS
            ? categoria.getHorasFixasPorComprovante().setScale(0, RoundingMode.FLOOR)
            : cargaElegivel.multiply(categoria.getPercentualAproveitamento()).divide(CEM, 0, RoundingMode.FLOOR);

        if (categoria.getTetoHoras() == null) {
            return new ResultadoCalculoCategoria(horasCalculadas, false, false);
        }

        BigDecimal tetoCategoria = BigDecimal.valueOf(categoria.getTetoHoras());
        BigDecimal saldoTetoCategoria = tetoCategoria
            .subtract(contexto.horasAcumuladasNaCategoria())
            .max(BigDecimal.ZERO);

        boolean tetoCategoriaExcedido = saldoTetoCategoria.compareTo(BigDecimal.ZERO) <= 0;

        BigDecimal horasAproveitaveis = horasCalculadas.min(saldoTetoCategoria);

        return new ResultadoCalculoCategoria(horasAproveitaveis, tetoCategoriaExcedido, false);
    }
}
