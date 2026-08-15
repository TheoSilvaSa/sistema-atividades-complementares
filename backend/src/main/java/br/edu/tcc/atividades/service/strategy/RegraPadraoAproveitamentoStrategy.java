package br.edu.tcc.atividades.service.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;

@Component
public class RegraPadraoAproveitamentoStrategy implements RegraAproveitamentoStrategy {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    @Override
    public ResultadoCalculoCategoria calcular(ContextoCalculoAproveitamento contexto) {
        CategoriaAtividade categoria = contexto.categoria();

        BigDecimal tetoCategoria = BigDecimal.valueOf(categoria.getTetoHoras());
        BigDecimal saldoTetoCategoria = tetoCategoria
            .subtract(contexto.horasAcumuladasNaCategoria())
            .max(BigDecimal.ZERO);

        boolean tetoCategoriaExcedido = saldoTetoCategoria.compareTo(BigDecimal.ZERO) <= 0;

        BigDecimal horasCalculadas = BigDecimal.valueOf(contexto.cargaHorariaLida())
            .multiply(categoria.getPercentualAproveitamento())
            .divide(CEM, 2, RoundingMode.HALF_UP);

        BigDecimal horasAproveitaveis = horasCalculadas.min(saldoTetoCategoria);

        return new ResultadoCalculoCategoria(horasAproveitaveis, tetoCategoriaExcedido);
    }
}
