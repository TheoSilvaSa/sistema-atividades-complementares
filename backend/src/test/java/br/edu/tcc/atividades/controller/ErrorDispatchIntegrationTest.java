package br.edu.tcc.atividades.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.edu.tcc.atividades.domain.entity.Usuario;
import br.edu.tcc.atividades.domain.enums.Role;
import br.edu.tcc.atividades.repository.UsuarioRepository;
import br.edu.tcc.atividades.security.JwtTokenProvider;
import jakarta.servlet.http.HttpServletResponse;

/**
 * O redirecionamento interno para /error (sendError ou exceção que escapa do Spring MVC) acontece fora da
 * cadeia que autenticou a requisição. Sem a liberação do DispatcherType.ERROR, qualquer erro desse tipo virava
 * 401, e o front-end encerrava a sessão. Precisa de servidor real: o MockMvc não faz esse redirecionamento.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"dev", "test"})
@Import(ErrorDispatchIntegrationTest.ErroController.class)
class ErrorDispatchIntegrationTest {

    @RestController
    static class ErroController {

        @GetMapping("/api/aluno/teste-error-dispatch")
        void erro(HttpServletResponse response) throws IOException {
            response.sendError(HttpStatus.SERVICE_UNAVAILABLE.value());
        }
    }

    @LocalServerPort
    private int porta;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UsuarioRepository usuarioRepository;

    private Usuario aluno;

    @BeforeEach
    void setUp() {
        aluno = usuarioRepository.save(Usuario.builder()
            .nome("Aluno Error Dispatch")
            .email("aluno.error.dispatch@teste.com")
            .senhaHash("hash-irrelevante")
            .role(Role.ROLE_ALUNO)
            .build());
    }

    @AfterEach
    void tearDown() {
        usuarioRepository.delete(aluno);
    }

    @Test
    void erroDespachadoParaError_deveManterOStatusRealEmVezDe401() throws Exception {
        String token = jwtTokenProvider.gerarToken(aluno.getEmail(), aluno.getRole());

        HttpResponse<String> resposta = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/aluno/teste-error-dispatch"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());

        assertThat(resposta.statusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
    }

    @Test
    void acessoDiretoAError_semToken_deveContinuarCom401() throws Exception {
        HttpResponse<String> resposta = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/error")).GET().build(),
            HttpResponse.BodyHandlers.ofString());

        assertThat(resposta.statusCode()).isEqualTo(HttpStatus.UNAUTHORIZED.value());
    }
}
