package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;

/**
 * Banco fora do ar na consulta de estado do JwtAuthenticationFilter: a requisição tem de falhar com 500, e não
 * com 401, que encerraria a sessão de todos os usuários no front. Precisa de servidor real, como o
 * ErrorDispatchIntegrationTest: a exceção sai do filtro e é tratada no dispatch de /error.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"dev", "test"})
class FalhaConsultaEstadoAcessoIntegrationTest {

    @LocalServerPort
    private int porta;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private UsuarioRepository usuarioRepository;

    @Test
    void falhaNaConsultaDeEstado_deveResponder500EmVezDe401() throws Exception {
        when(usuarioRepository.buscarEstadoAcesso(anyString()))
            .thenThrow(new DataAccessResourceFailureException("banco fora do ar"));
        String token = jwtTokenProvider.gerarToken("aluno.falha@teste.com", Role.ROLE_ALUNO);

        HttpResponse<String> resposta = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/aluno/dashboard"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());

        assertThat(resposta.statusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR.value());
    }
}
