package br.edu.tcc.atividades.service.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.domain.entity.CategoriaAtividade;
import br.edu.tcc.atividades.domain.enums.EixoAcademico;
import br.edu.tcc.atividades.domain.enums.ModoCalculoCategoria;

class RegraPadraoAproveitamentoStrategyTest {

    private final RegraPadraoAproveitamentoStrategy strategy = new RegraPadraoAproveitamentoStrategy();

    @Test
    void calcular_deveAplicarPercentualQuandoResultadoFicaAbaixoDoTeto() {
        CategoriaAtividade categoria = categoriaPercentual(100, "50.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(20, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("10.00");
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
        assertThat(resultado.abaixoDoPiso()).isFalse();
    }

    @Test
    void calcular_deveLimitarExatamenteNoSaldoRestanteDoTeto() {
        CategoriaAtividade categoria = categoriaPercentual(100, "50.00", null, null);

        // saldo restante = 100 - 90 = 10; 100h lidas a 50% dariam 50h, mas deve ficar limitado a 10h.
        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(100, categoria, BigDecimal.valueOf(90), BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("10.00");
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
    }

    @Test
    void calcular_deveSinalizarTetoExcedidoQuandoSaldoJaEstaZerado() {
        CategoriaAtividade categoria = categoriaPercentual(100, "50.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(20, categoria, BigDecimal.valueOf(100), BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("0.00");
        assertThat(resultado.tetoCategoriaExcedido()).isTrue();
        assertThat(resultado.abaixoDoPiso()).isFalse();
    }

    @Test
    void calcular_deveSinalizarTetoExcedidoQuandoAcumuladoUltrapassaOTeto() {
        CategoriaAtividade categoria = categoriaPercentual(100, "50.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(20, categoria, BigDecimal.valueOf(120), BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("0.00");
        assertThat(resultado.tetoCategoriaExcedido()).isTrue();
    }

    @Test
    void calcular_deveRetornarZeroQuandoCargaLidaAbaixoDoPiso() {
        // Ex.: "Cursos/Minicursos em outras instituições" — mínimo 10h, percentual 10%.
        CategoriaAtividade categoria = categoriaPercentual(40, "10.00", 10, 100);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(9, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.abaixoDoPiso()).isTrue();
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("0.00");
    }

    @Test
    void calcular_devePassarNoPisoQuandoCargaLidaIgualAoMinimo() {
        CategoriaAtividade categoria = categoriaPercentual(40, "10.00", 10, 100);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(10, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.abaixoDoPiso()).isFalse();
        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("1.00");
    }

    @Test
    void calcular_deveLimitarCargaElegivelAoTetoDoComprovanteAntesDoPercentual() {
        // "Cursos/Minicursos no SENAI / Fatesg" — mín 10h, máx 200h, computa 25%.
        CategoriaAtividade categoria = categoriaPercentual(40, "25.00", 10, 200);

        // 300h declaradas, mas o comprovante só é elegível até 200h -> 200 * 25% = 50h.
        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(300, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("40.00");
    }

    @Test
    void calcular_deveTruncarFracaoParaBaixoConformePoliticaDeNaoComputarFracoesDeHora() {
        // Cenário real: certificado com 94h, categoria com 10% de aproveitamento.
        // 94 * 10% = 9.4h -> deve truncar para 9h, nunca arredondar para 9h ou 10h por HALF_UP.
        CategoriaAtividade categoria = categoriaPercentual(40, "10.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(94, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("9");
        assertThat(resultado.horasAproveitaveis().scale()).isZero();
    }

    @Test
    void calcular_deveTruncarNoveVirgulaOitoParaNove() {
        // 98h a 10% = 9.8h antes do truncamento -> deve virar 9h, não arredondar para 10h.
        CategoriaAtividade categoria = categoriaPercentual(40, "10.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(98, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("9");
    }

    @Test
    void calcular_deveTruncarNoveVirgulaNoveParaNove() {
        // 99h a 10% = 9.9h antes do truncamento -> deve virar 9h, não arredondar para 10h.
        CategoriaAtividade categoria = categoriaPercentual(40, "10.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(99, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("9");
    }

    @Test
    void calcular_deveTruncarHorasFixasFracionariasPorDefesa() {
        // Convenção é cadastrar horasFixasPorComprovante sempre inteiro, mas o truncamento
        // também é aplicado nesse ramo por defesa, caso um valor fracionário seja configurado.
        CategoriaAtividade categoria = categoriaHorasFixas(100, new BigDecimal("15.90"), null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(10, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("15");
    }

    @Test
    void calcular_deveAtribuirValorFixoIndependenteDaCargaLidaQuandoDentroDoIntervalo() {
        // "Participação em seminários/simpósios na Fatesg" — mín 2h, máx 4h, computa 2h fixas.
        CategoriaAtividade categoria = categoriaHorasFixas(100, BigDecimal.valueOf(2), 2, 4);

        ResultadoCalculoCategoria resultadoComTres = strategy.calcular(
            new ContextoCalculoAproveitamento(3, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));
        ResultadoCalculoCategoria resultadoComQuatro = strategy.calcular(
            new ContextoCalculoAproveitamento(4, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultadoComTres.horasAproveitaveis()).isEqualByComparingTo("2.00");
        assertThat(resultadoComQuatro.horasAproveitaveis()).isEqualByComparingTo("2.00");
    }

    @Test
    void calcular_horasFixasSemMinimoOuMaximoDeveSempreComputarOValorFixo() {
        // "Publicação de resumo técnico-científico" — sem mín/máx, computa 10h fixas.
        CategoriaAtividade categoria = categoriaHorasFixas(20, BigDecimal.valueOf(10), null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(1, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.abaixoDoPiso()).isFalse();
        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("10.00");
    }

    @Test
    void calcular_horasFixasDeveLimitarAoSaldoRestanteDaCategoria() {
        CategoriaAtividade categoria = categoriaHorasFixas(30, BigDecimal.valueOf(30), 30, 30);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(30, categoria, BigDecimal.valueOf(20), BigDecimal.ZERO, 200));

        // saldo restante = 30 - 20 = 10, menor que o valor fixo de 30h.
        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("10.00");
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
    }

    @Test
    void calcular_semTetoNaoDeveLimitarPeloAcumuladoNaCategoria() {
        // "Participação em seminários/simpósios na Fatesg" — sem restrição, mín 2h, máx 4h, computa 2h fixas.
        CategoriaAtividade categoria = categoriaHorasFixas(null, BigDecimal.valueOf(2), 2, 4);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(4, categoria, BigDecimal.valueOf(150), BigDecimal.valueOf(150), 200));

        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("2");
        assertThat(resultado.tetoCategoriaExcedido()).isFalse();
        assertThat(resultado.abaixoDoPiso()).isFalse();
    }

    @Test
    void calcular_semTetoDeveManterPisoEMaximoDoComprovante() {
        CategoriaAtividade categoria = categoriaPercentual(null, "25.00", 10, 200);

        ResultadoCalculoCategoria abaixoDoPiso = strategy.calcular(
            new ContextoCalculoAproveitamento(9, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));
        ResultadoCalculoCategoria acimaDoMaximo = strategy.calcular(
            new ContextoCalculoAproveitamento(300, categoria, BigDecimal.valueOf(500), BigDecimal.ZERO, 200));

        assertThat(abaixoDoPiso.abaixoDoPiso()).isTrue();
        assertThat(abaixoDoPiso.horasAproveitaveis()).isEqualByComparingTo("0");
        assertThat(acimaDoMaximo.horasAproveitaveis()).isEqualByComparingTo("50");
        assertThat(acimaDoMaximo.tetoCategoriaExcedido()).isFalse();
    }

    @Test
    void calcular_deveRetornarAbaixoDoPisoQuandoCargaLidaForNula() {
        CategoriaAtividade categoria = categoriaPercentual(100, "50.00", null, null);

        ResultadoCalculoCategoria resultado = strategy.calcular(
            new ContextoCalculoAproveitamento(null, categoria, BigDecimal.ZERO, BigDecimal.ZERO, 200));

        assertThat(resultado.abaixoDoPiso()).isTrue();
        assertThat(resultado.horasAproveitaveis()).isEqualByComparingTo("0.00");
    }

    private CategoriaAtividade categoriaPercentual(Integer tetoHoras, String percentual, Integer horasMinimas, Integer horasMaximas) {
        return CategoriaAtividade.builder()
            .id(1L)
            .nome("Monitoria")
            .tetoHoras(tetoHoras)
            .eixoAcademico(EixoAcademico.EXTENSAO)
            .modoCalculo(ModoCalculoCategoria.PERCENTUAL)
            .percentualAproveitamento(new BigDecimal(percentual))
            .horasMinimasComprovante(horasMinimas)
            .horasMaximasComprovante(horasMaximas)
            .ativa(true)
            .build();
    }

    private CategoriaAtividade categoriaHorasFixas(Integer tetoHoras, BigDecimal horasFixas, Integer horasMinimas, Integer horasMaximas) {
        return CategoriaAtividade.builder()
            .id(2L)
            .nome("Seminário Fatesg")
            .tetoHoras(tetoHoras)
            .eixoAcademico(EixoAcademico.ENSINO)
            .modoCalculo(ModoCalculoCategoria.HORAS_FIXAS)
            .horasFixasPorComprovante(horasFixas)
            .horasMinimasComprovante(horasMinimas)
            .horasMaximasComprovante(horasMaximas)
            .ativa(true)
            .build();
    }
}
