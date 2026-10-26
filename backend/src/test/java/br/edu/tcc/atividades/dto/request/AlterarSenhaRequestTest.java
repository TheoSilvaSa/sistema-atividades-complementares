package br.edu.tcc.atividades.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class AlterarSenhaRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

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
    void novaSenhaComLetrasNumerosEOitoCaracteres_deveSerValida() {
        assertThat(validator.validate(new AlterarSenhaRequest("x", "abcdefg1"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc1234", "abcdefgh", "12345678", "        "})
    void novaSenhaForaDoPadrao_deveSerInvalida(String novaSenha) {
        assertThat(camposInvalidos(new AlterarSenhaRequest("senhaAtual", novaSenha))).containsOnly("novaSenha");
    }

    @Test
    void novaSenhaAcimaDe72Caracteres_deveSerInvalida() {
        assertThat(camposInvalidos(new AlterarSenhaRequest("senhaAtual", "a".repeat(72) + "1"))).containsOnly("novaSenha");
    }

    @Test
    void senhaAtualForaDoPadraoNovo_naoDeveSerValidadaQuantoAoFormato() {
        assertThat(validator.validate(new AlterarSenhaRequest("1", "abcdefg1"))).isEmpty();
    }

    @Test
    void senhaAtualEmBranco_deveSerInvalida() {
        assertThat(camposInvalidos(new AlterarSenhaRequest(" ", "abcdefg1"))).containsOnly("senhaAtual");
    }

    private Set<String> camposInvalidos(AlterarSenhaRequest request) {
        Set<ConstraintViolation<AlterarSenhaRequest>> violacoes = validator.validate(request);
        return violacoes.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }
}
