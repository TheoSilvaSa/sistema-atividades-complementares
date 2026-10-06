package br.edu.tcc.atividades.domain.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class SituacaoAlunoTest {

    @Test
    void de_deveSerAptoQuandoHorasAprovadasAtingemACargaExigida() {
        assertThat(SituacaoAluno.de(200, new BigDecimal("200.00"))).isEqualTo(SituacaoAluno.APTO);
        assertThat(SituacaoAluno.de(200, new BigDecimal("250.00"))).isEqualTo(SituacaoAluno.APTO);
    }

    @Test
    void de_deveSerPendenteQuandoHorasAprovadasFicamAbaixoDaCargaExigida() {
        assertThat(SituacaoAluno.de(200, new BigDecimal("199.99"))).isEqualTo(SituacaoAluno.PENDENTE);
    }

    @Test
    void de_deveSerPendenteSemCargaExigidaValidaOuSemHoras() {
        assertThat(SituacaoAluno.de(null, BigDecimal.TEN)).isEqualTo(SituacaoAluno.PENDENTE);
        assertThat(SituacaoAluno.de(0, BigDecimal.TEN)).isEqualTo(SituacaoAluno.PENDENTE);
        assertThat(SituacaoAluno.de(200, null)).isEqualTo(SituacaoAluno.PENDENTE);
    }
}
