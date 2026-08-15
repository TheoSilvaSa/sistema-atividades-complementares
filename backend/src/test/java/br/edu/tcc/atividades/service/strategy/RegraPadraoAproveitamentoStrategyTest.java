package br.edu.tcc.atividades.service.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;

class RegraPadraoAproveitamentoStrategyTest {

    private final RegraPadraoAproveitamentoStrategy strategy = new RegraPadraoAproveitamentoStrategy();

    @Test
    void calcular_deveAplicarPercentualQuandoResultadoFicaAbaixoDoTeto() {
        CategoriaAtividade categoria = categoria(100, "50.00");

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(20, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("10.00");
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
    }

    @Test
    void calcular_deveLimitarExatamenteNoSaldoRestanteDoTeto() {
        CategoriaAtividade categoria = categoria(100, "50.00");

        // saldo restante = 100 - 90 = 10; 100h lidas a 50% dariam 50h, mas deve ficar limitado a 10h.
        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(100, categoria, BigDecimal.valueOf(90), BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("10.00");
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
    }

    @Test
    void calcular_deveSinalizarTetoExcedidoQuandoSaldoJaEstaZerado() {
        CategoriaAtividade categoria = categoria(100, "50.00");

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(20, categoria, BigDecimal.valueOf(100), BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("0.00");
        assertThat(resultado.tetoCategoriaExcedido()).isTrue();
    }

    @Test
    void calcular_deveSinalizarTetoExcedidoQuandoAcumuladoUltrapassaOTeto() {
        CategoriaAtividade categoria = categoria(100, "50.00");

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(20, categoria, BigDecimal.valueOf(120), BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("0.00");
        assertThat(resultado.tetoCategoriaExcedido()).isTrue();
    }

    private CategoriaAtividade categoria(int tetoHoras, String percentual) {
        return CategoriaAtividade.builder()
            .id(1L)
            .nome("Monitoria")
            .tetoHoras(tetoHoras)
            .percentualAproveitamento(new BigDecimal(percentual))
            .ativa(true)
            .build();
    }
}
