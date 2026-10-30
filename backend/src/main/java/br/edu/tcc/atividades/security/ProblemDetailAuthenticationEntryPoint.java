package br.edu.tcc.atividades.security;

import java.io.IOException;
import java.net.URI;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.exception.ProblemDetailFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProblemDetailAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        ProblemDetail problemDetail = request.getAttribute(MotivoRecusaSessao.ATRIBUTO) instanceof MotivoRecusaSessao motivo
            ? sessaoRecusada(motivo)
            : ProblemDetailFactory.criar(HttpStatus.UNAUTHORIZED, "Autenticação necessária. Faça login novamente.");
        problemDetail.setInstance(URI.create(request.getRequestURI()));

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), problemDetail);
    }

    /** O front reconhece o "codigo", encerra a sessão e mostra a mensagem na tela de login, sem toast. */
    private static ProblemDetail sessaoRecusada(MotivoRecusaSessao motivo) {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(HttpStatus.UNAUTHORIZED, motivo.detalhe());
        problemDetail.setProperty("codigo", motivo.name());
        return problemDetail;
    }
}
