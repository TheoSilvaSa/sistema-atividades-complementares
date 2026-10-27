package br.edu.tcc.atividades.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import br.edu.tcc.atividades.dto.request.AlterarSenhaRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class GeradorSenhaProvisoriaTest {

    private static final int AMOSTRAS = 1_000;

    private static ValidatorFactory factory;
    private static Validator validator;

    private final GeradorSenhaProvisoria gerador = new GeradorSenhaProvisoria();

    @BeforeAll
    static void iniciarValidador() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void fecharValidador() {
        factory.close();
    }

    @Test
    void gerar_deveTerDozeCaracteresAlfanumericosComLetraENumero() {
        gerarAmostras().forEach(senha -> {
            assertThat(senha).hasSize(12).matches("^[A-Za-z0-9]+$");
            assertThat(senha.chars().anyMatch(Character::isLetter)).as(senha).isTrue();
            assertThat(senha.chars().anyMatch(Character::isDigit)).as(senha).isTrue();
        });
    }

    @Test
    void gerar_naoDeveConterCaracteresAmbiguos() {
        gerarAmostras().forEach(senha -> assertThat(senha).doesNotContainAnyWhitespaces()
            .doesNotContain("0", "O", "o", "1", "l", "I"));
    }

    @Test
    void gerar_deveAtenderARegraDaTrocaDeSenha() {
        gerarAmostras().forEach(senha ->
            assertThat(validator.validate(new AlterarSenhaRequest("atual", senha))).as(senha).isEmpty());
    }

    @Test
    void gerar_deveProduzirSenhasDiferentes() {
        List<String> senhas = gerarAmostras();

        assertThat(new HashSet<>(senhas)).hasSize(AMOSTRAS);
    }

    @Test
    void gerar_deveUsarTodoOAlfabetoAoLongoDasAmostras() {
        Set<Character> usados = new HashSet<>();
        gerarAmostras().forEach(senha -> senha.chars().forEach(c -> usados.add((char) c)));

        assertThat(usados).hasSize(GeradorSenhaProvisoria.LETRAS.length() + GeradorSenhaProvisoria.NUMEROS.length());
    }

    private List<String> gerarAmostras() {
        return IntStream.range(0, AMOSTRAS).mapToObj(i -> gerador.gerar()).toList();
    }
}
