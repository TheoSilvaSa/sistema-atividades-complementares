package br.edu.tcc.atividades.security;

import java.io.IOException;
import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import br.edu.tcc.atividades.exception.ProblemDetailFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        ProblemDetail problemDetail = trocaSenhaPendente()
            ? trocaSenhaObrigatoria()
            : ProblemDetailFactory.criar(HttpStatus.FORBIDDEN, "Acesso negado para este recurso.");
        problemDetail.setInstance(URI.create(request.getRequestURI()));

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), problemDetail);
    }

    private static boolean trocaSenhaPendente() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
            .anyMatch(autoridade -> TrocaSenhaObrigatoria.AUTORIDADE.equals(autoridade.getAuthority()));
    }

    /** O front reconhece o "codigo" e leva o usuário à tela de troca, sem toast e sem encerrar a sessão. */
    private static ProblemDetail trocaSenhaObrigatoria() {
        ProblemDetail problemDetail = ProblemDetailFactory.criar(
            HttpStatus.FORBIDDEN, "Troque a senha provisória para continuar.");
        problemDetail.setProperty("codigo", TrocaSenhaObrigatoria.CODIGO);
        return problemDetail;
    }
}
