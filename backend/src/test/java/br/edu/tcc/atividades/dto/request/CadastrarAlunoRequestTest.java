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

class CadastrarAlunoRequestTest {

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
    void construtor_deveRemoverEspacosEColocarOEmailEmMinusculas() {
        CadastrarAlunoRequest request = new CadastrarAlunoRequest("  Maria Souza ", " Maria.Souza@FATESG.edu.br ", " ab-12 ", 1L);

        assertThat(request.nome()).isEqualTo("Maria Souza");
        assertThat(request.email()).isEqualTo("maria.souza@fatesg.edu.br");
        assertThat(request.matricula()).isEqualTo("ab-12");
        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void construtor_comCamposNulos_naoDeveFalhar() {
        assertThat(camposInvalidos(new CadastrarAlunoRequest(null, null, null, null)))
            .containsExactlyInAnyOrder("nome", "email", "matricula", "cursoId");
    }

    @Test
    void camposEmBranco_devemSerInvalidos() {
        assertThat(camposInvalidos(new CadastrarAlunoRequest("   ", " ", "  ", 1L)))
            .containsExactlyInAnyOrder("nome", "email", "matricula");
    }

    @Test
    void tamanhos_devemSerMedidosSemOsEspacosDasPontas() {
        String nome = "a".repeat(150);
        String email = "a".repeat(60) + "@" + "b".repeat(59) + "." + "c".repeat(59);
        String matricula = "1".repeat(30);

        assertThat(validator.validate(new CadastrarAlunoRequest(" " + nome + " ", " " + email + " ", " " + matricula + " ", 1L)))
            .isEmpty();
        assertThat(camposInvalidos(new CadastrarAlunoRequest(nome + "a", "a" + email, matricula + "1", 1L)))
            .containsExactlyInAnyOrder("nome", "email", "matricula");
    }

    @ParameterizedTest
    @ValueSource(strings = {"sem-arroba", "dois@@teste.com", "espaco no@teste.com"})
    void emailForaDoFormato_deveSerInvalido(String email) {
        assertThat(camposInvalidos(new CadastrarAlunoRequest("Maria", email, "2026001", 1L))).containsOnly("email");
    }

    @ParameterizedTest
    @ValueSource(strings = {"20261001", "COORD001", "2026.01-A/3"})
    void matriculaComLetrasNumerosPontoHifenOuBarra_deveSerValida(String matricula) {
        assertThat(validator.validate(new CadastrarAlunoRequest("Maria", "maria@teste.com", matricula, 1L))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026 001", "2026_001", "ação1", "=1+1"})
    void matriculaComOutrosCaracteres_deveSerInvalida(String matricula) {
        assertThat(camposInvalidos(new CadastrarAlunoRequest("Maria", "maria@teste.com", matricula, 1L))).containsOnly("matricula");
    }

    private Set<String> camposInvalidos(CadastrarAlunoRequest request) {
        Set<ConstraintViolation<CadastrarAlunoRequest>> violacoes = validator.validate(request);
        return violacoes.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }
}
