package br.edu.tcc.atividades.dto.request;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LoginRequestTest {

    @Test
    void construtor_deveRemoverEspacosEColocarOEmailEmMinusculasSemMexerNaSenha() {
        LoginRequest request = new LoginRequest("  Aluno@FATESG.edu.br ", " Senha 123 ");

        assertThat(request.email()).isEqualTo("aluno@fatesg.edu.br");
        assertThat(request.senha()).isEqualTo(" Senha 123 ");
    }

    @Test
    void construtor_comEmailNulo_naoDeveFalhar() {
        assertThat(new LoginRequest(null, "x").email()).isNull();
    }
}
