package br.edu.tcc.atividades.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class BancoDeTestesGuardTest {

    private final BancoDeTestesGuard guard = new BancoDeTestesGuard();

    @Test
    void extraiNomeDoBancoIgnorandoParametros() {
        assertThat(BancoDeTestesGuard.nomeDoBanco("jdbc:postgresql://localhost:5432/atividades_complementares_test"))
                .isEqualTo("atividades_complementares_test");
        assertThat(BancoDeTestesGuard.nomeDoBanco("jdbc:postgresql://db:5432/banco_test?sslmode=disable"))
                .isEqualTo("banco_test");
    }

    @Test
    void aceitaBancoComSufixoTest() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/atividades_complementares_test");

        assertThatCode(() -> guard.postProcessEnvironment(environment, null)).doesNotThrowAnyException();
    }

    @Test
    void rejeitaBancoDeDesenvolvimento() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/atividades_complementares");

        assertThatThrownBy(() -> guard.postProcessEnvironment(environment, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"atividades_complementares\"")
                .hasMessageContaining("TEST_DB_NAME");
    }

    @Test
    void rejeitaSufixoApenasNosParametros() {
        assertThatThrownBy(() -> BancoDeTestesGuard.validar("jdbc:postgresql://localhost:5432/producao?app=x_test"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ignoraContextoSemDatasource() {
        assertThatCode(() -> guard.postProcessEnvironment(new MockEnvironment(), null)).doesNotThrowAnyException();
    }
}
